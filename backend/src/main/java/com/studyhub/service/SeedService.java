package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.common.JsonCodec;
import com.studyhub.dto.CourseDtos.CourseSectionDto;
import com.studyhub.model.MediaAssetEntity;
import com.studyhub.model.PracticePackageEntity;
import com.studyhub.model.UserCourseEntity;
import com.studyhub.repository.AppPreferenceRepository;
import com.studyhub.repository.MediaAssetRepository;
import com.studyhub.repository.PracticePackageRepository;
import com.studyhub.repository.QuizAttemptRepository;
import com.studyhub.repository.UserCourseRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.core.io.Resource;
import org.springframework.core.io.support.PathMatchingResourcePatternResolver;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Slf4j
@Service
@RequiredArgsConstructor
public class SeedService {

	private final PracticePackageRepository packageRepository;
	private final QuizAttemptRepository attemptRepository;
	private final MediaAssetRepository assetRepository;
	private final AppPreferenceRepository preferenceRepository;
	private final UserCourseRepository courseRepository;
	private final JsonCodec jsonCodec;

	/** Called on startup: guarantees all shared read-only seed diagram assets exist in DB. */
	@Transactional
	public void seedSharedAssetsIfMissing() {
		int inserted = insertSharedSeedAssets();
		if (inserted > 0) {
			log.info("Seeded {} shared media assets from classpath.", inserted);
		}
	}

	/** Called on user registration: populates default courses and all default packages for that user. */
	@Transactional
	public void seedForUser(String userId) {
		insertSharedSeedAssets();
		insertDefaultCoursesForUser(userId);
		insertDefaultPackagesForUser(userId);
	}

	/** Resets ONLY the currently authenticated user's data back to default seed courses & packages. */
	@Transactional
	public void resetCurrentUserToSeedData() {
		String userId = AuthContext.requireUserId();
		log.info("Resetting Study Hub data for user {} to default seed data...", userId);
		attemptRepository.deleteByOwnerUserId(userId);
		packageRepository.deleteByOwnerUserId(userId);
		courseRepository.deleteByOwnerUserId(userId);
		preferenceRepository.deleteByOwnerUserId(userId);
		attemptRepository.flush();
		packageRepository.flush();
		courseRepository.flush();
		preferenceRepository.flush();
		seedForUser(userId);
	}

	private void insertDefaultCoursesForUser(String userId) {
		List<UserCourseEntity> courses = List.of(
				UserCourseEntity.builder()
						.id("crs-" + shortId())
						.ownerUserId(userId)
						.code("KASDAD")
						.slug("kasdad")
						.name("Kecerdasan Artifisial & Sains Data Dasar")
						.sectionsJson(jsonCodec.write(List.of(
								new CourseSectionDto("latihan-uas", "Latihan UAS"),
								new CourseSectionDto("latihan-scele", "Latihan SCELE"),
								new CourseSectionDto("worksheet", "Worksheet"),
								new CourseSectionDto("latihan-slide", "Latihan Slide")
						)))
						.active(true)
						.sortOrder(1)
						.build(),
				UserCourseEntity.builder()
						.id("crs-" + shortId())
						.ownerUserId(userId)
						.code("JARKOMDAT")
						.slug("jarkomdat")
						.name("Jaringan Komputer")
						.sectionsJson(jsonCodec.write(List.of(
								new CourseSectionDto("latihan-kuis", "Latihan Kuis"),
								new CourseSectionDto("latihan-uas", "Latihan UAS"),
								new CourseSectionDto("latihan-scele", "Latihan SCELE"),
								new CourseSectionDto("latihan-slide", "Latihan Slide")
						)))
						.active(true)
						.sortOrder(2)
						.build(),
				UserCourseEntity.builder()
						.id("crs-" + shortId())
						.ownerUserId(userId)
						.code("ANAPERANCIS")
						.slug("anaperancis")
						.name("Analisis & Perancangan Sistem")
						.sectionsJson(jsonCodec.write(List.of(
								new CourseSectionDto("latihan-scele", "Latihan SCELE"),
								new CourseSectionDto("latihan-slide", "Latihan Slide")
						)))
						.active(true)
						.sortOrder(3)
						.build()
		);
		courseRepository.saveAll(courses);
	}

	private void insertDefaultPackagesForUser(String userId) {
		JsonNode packagesNode = readClasspathJson("seed/packages.json");
		String userPrefix = userId.length() > 12 ? userId.substring(4, 12) : userId;
		List<PracticePackageEntity> packages = new ArrayList<>();
		if (packagesNode.isArray()) {
			for (JsonNode node : packagesNode) {
				String baseId = node.path("id").asString("pkg-" + shortId());
				String scopedId = userPrefix + "--" + baseId;
				if (scopedId.length() > 128) {
					scopedId = scopedId.substring(0, 128);
				}
				packages.add(PracticePackageEntity.builder()
						.id(scopedId)
						.ownerUserId(userId)
						.course(node.path("course").asString().toUpperCase())
						.section(node.path("section").asString().toLowerCase())
						.title(node.path("title").asString())
						.description(node.path("description").asString(""))
						.suggestedMinutes(node.path("suggestedMinutes").asInt(45))
						.topicsJson(jsonCodec.write(node.path("topics")))
						.difficulty(node.path("difficulty").asString("medium"))
						.allowOpenBook(node.path("allowOpenBook").asBoolean(false))
						.cheatSheet(node.hasNonNull("cheatSheet") ? node.path("cheatSheet").asString() : null)
						.questionsJson(jsonCodec.write(node.path("questions")))
						.seed(true)
						.build());
			}
		}
		packageRepository.saveAll(packages);
		log.info("Seeded {} practice packages for user {}.", packages.size(), userId);
	}

	private int insertSharedSeedAssets() {
		try {
			PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
			Resource[] resources = resolver.getResources("classpath*:seed/assets/*");
			List<MediaAssetEntity> assets = new ArrayList<>();
			for (Resource res : resources) {
				String filename = res.getFilename();
				if (filename == null || filename.isBlank() || !res.isReadable()) continue;
				if (assetRepository.findByName(filename).isPresent()) continue;
				byte[] bytes;
				try (InputStream in = res.getInputStream()) {
					bytes = in.readAllBytes();
				}
				if (bytes.length == 0) continue;
				assets.add(MediaAssetEntity.builder()
						.id("ast-" + shortId())
						.ownerUserId(null)
						.name(filename)
						.mimeType(guessMimeType(filename))
						.data(bytes)
						.sizeBytes(bytes.length)
						.build());
			}
			if (!assets.isEmpty()) {
				assetRepository.saveAll(assets);
			}
			return assets.size();
		} catch (IOException e) {
			log.warn("Failed to load seed/assets: {}", e.getMessage());
			return 0;
		}
	}

	private static String shortId() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
	}

	private static String guessMimeType(String filename) {
		String lower = filename.toLowerCase();
		if (lower.endsWith(".jpg") || lower.endsWith(".jpeg")) return "image/jpeg";
		if (lower.endsWith(".webp")) return "image/webp";
		if (lower.endsWith(".svg")) return "image/svg+xml";
		if (lower.endsWith(".gif")) return "image/gif";
		return "image/png";
	}

	private JsonNode readClasspathJson(String path) {
		ClassPathResource resource = new ClassPathResource(path);
		try (InputStream in = resource.getInputStream()) {
			String raw = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			return jsonCodec.readTree(raw);
		} catch (IOException e) {
			throw new IllegalStateException("Failed to read seed resource: " + path, e);
		}
	}
}
