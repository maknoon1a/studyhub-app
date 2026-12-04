package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.auth.OwnerPolicy;
import com.studyhub.common.JsonCodec;
import com.studyhub.dto.CourseDtos.BuiltinCourseCatalogDto;
import com.studyhub.dto.CourseDtos.CourseDto;
import com.studyhub.dto.CourseDtos.CourseSectionDto;
import com.studyhub.dto.CourseDtos.InstallBuiltinsResult;
import com.studyhub.model.BuiltinCourseEntity;
import com.studyhub.model.BuiltinPackageEntity;
import com.studyhub.model.MediaAssetEntity;
import com.studyhub.model.PracticePackageEntity;
import com.studyhub.model.UserCourseEntity;
import com.studyhub.repository.AppPreferenceRepository;
import com.studyhub.repository.BuiltinCourseRepository;
import com.studyhub.repository.BuiltinPackageRepository;
import com.studyhub.repository.MediaAssetRepository;
import com.studyhub.repository.PracticePackageRepository;
import com.studyhub.repository.QuizAttemptRepository;
import com.studyhub.repository.UserCourseRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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

	private record InitialCourseSpec(
			String code,
			String slug,
			String name,
			int sortOrder,
			List<CourseSectionDto> sections
	) {}

	private static final List<InitialCourseSpec> INITIAL_COURSES = List.of(
			new InitialCourseSpec(
					"KASDAD",
					"kasdad",
					"Kecerdasan Artifisial & Sains Data Dasar",
					1,
					List.of(
							new CourseSectionDto("latihan-uas", "Latihan UAS"),
							new CourseSectionDto("latihan-scele", "Latihan SCELE"),
							new CourseSectionDto("worksheet", "Worksheet"),
							new CourseSectionDto("latihan-slide", "Latihan Slide")
					)
			),
			new InitialCourseSpec(
					"JARKOMDAT",
					"jarkomdat",
					"Jaringan Komputer",
					2,
					List.of(
							new CourseSectionDto("latihan-kuis", "Latihan Kuis"),
							new CourseSectionDto("latihan-uas", "Latihan UAS"),
							new CourseSectionDto("latihan-scele", "Latihan SCELE"),
							new CourseSectionDto("latihan-slide", "Latihan Slide")
					)
			),
			new InitialCourseSpec(
					"ENGLISH",
					"english",
					"English & TOEFL Preparation",
					3,
					List.of(
							new CourseSectionDto("performance", "Performance"),
							new CourseSectionDto("grammar", "Grammar"),
							new CourseSectionDto("structure-written", "Structure & Written Expression"),
							new CourseSectionDto("reading", "Reading"),
							new CourseSectionDto("vocabulary", "Academic Vocabulary"),
							new CourseSectionDto("writing", "Academic Writing"),
							new CourseSectionDto("tryout", "Tryout TOEFL")
					)
			),
			new InitialCourseSpec(
					"ANAP",
					"anap",
					"Analisis dan Perancangan Sistem Informasi",
					4,
					List.of(
							new CourseSectionDto("latihan-materi", "Latihan Materi"),
							new CourseSectionDto("studi-kasus", "Studi Kasus & Ujian")
					)
			)
	);

	private final BuiltinCourseRepository builtinCourseRepository;
	private final BuiltinPackageRepository builtinPackageRepository;
	private final PracticePackageRepository packageRepository;
	private final QuizAttemptRepository attemptRepository;
	private final MediaAssetRepository assetRepository;
	private final AppPreferenceRepository preferenceRepository;
	private final UserCourseRepository courseRepository;
	private final OwnerPolicy ownerPolicy;
	private final JsonCodec jsonCodec;

	/** Called on startup: seeds DB-backed built-in courses & missing seed packages from classpath. */
	@Transactional
	public void seedBuiltinCatalogIfMissing() {
		int coursesAdded = 0;
		for (InitialCourseSpec spec : INITIAL_COURSES) {
			if (!builtinCourseRepository.existsById(spec.code())) {
				builtinCourseRepository.save(BuiltinCourseEntity.builder()
						.code(spec.code())
						.slug(spec.slug())
						.name(spec.name())
						.sectionsJson(jsonCodec.write(spec.sections()))
						.sortOrder(spec.sortOrder())
						.build());
				coursesAdded++;
			} else if ("ENGLISH".equals(spec.code())) {
				builtinCourseRepository.findById("ENGLISH").ifPresent(ec -> {
					String ensured = ensureLeadingSection(ec.getSectionsJson(), new CourseSectionDto("performance", "Performance"));
					if (!ensured.equals(ec.getSectionsJson())) {
						ec.setSectionsJson(ensured);
						builtinCourseRepository.save(ec);
					}
				});
			}
		}

		Set<String> activeBuiltinCourses = new HashSet<>();
		for (BuiltinCourseEntity bc : builtinCourseRepository.findAll()) {
			activeBuiltinCourses.add(bc.getCode().toUpperCase(Locale.ROOT));
		}

		Set<String> existingPkgIds = new HashSet<>();
		for (BuiltinPackageEntity bp : builtinPackageRepository.findAll()) {
			existingPkgIds.add(bp.getId());
		}

		int pkgsAdded = 0;
		JsonNode packagesNode = readClasspathJson("seed/packages.json");
		List<BuiltinPackageEntity> batch = new ArrayList<>();
		if (packagesNode.isArray()) {
			for (JsonNode node : packagesNode) {
				String id = node.path("id").asString("").trim();
				String course = node.path("course").asString("").trim().toUpperCase(Locale.ROOT);
				if (id.isEmpty() || existingPkgIds.contains(id) || !activeBuiltinCourses.contains(course)) continue;
				existingPkgIds.add(id);
				batch.add(BuiltinPackageEntity.builder()
						.id(id)
						.course(course)
						.section(node.path("section").asString("").toLowerCase(Locale.ROOT))
						.title(node.path("title").asString(""))
						.description(node.path("description").asString(""))
						.suggestedMinutes(Math.max(1, node.path("suggestedMinutes").asInt(30)))
						.topicsJson(jsonCodec.write(node.path("topics")))
						.difficulty(node.path("difficulty").asString("medium"))
						.allowOpenBook(node.path("allowOpenBook").asBoolean(false))
						.cheatSheet(node.hasNonNull("cheatSheet") ? node.path("cheatSheet").asString() : null)
						.questionsJson(jsonCodec.write(node.path("questions")))
						.build());
			}
		}
		if (!batch.isEmpty()) {
			builtinPackageRepository.saveAll(batch);
			pkgsAdded = batch.size();
		}

		// Ensure any existing user's ENGLISH course has 'performance' as its top subsidebar
		for (UserCourseEntity uc : courseRepository.findAll()) {
			if ("ENGLISH".equalsIgnoreCase(uc.getCode())) {
				String ensured = ensureLeadingSection(uc.getSectionsJson(), new CourseSectionDto("performance", "Performance"));
				if (!ensured.equals(uc.getSectionsJson())) {
					uc.setSectionsJson(ensured);
					courseRepository.save(uc);
				}
			}
		}

		if (coursesAdded > 0 || pkgsAdded > 0) {
			log.info("Initialized DB built-in catalog: +{} courses, +{} packages.", coursesAdded, pkgsAdded);
		}
	}

	/** Called on startup: guarantees all shared protected seed diagram assets exist in DB. */
	@Transactional
	public void seedSharedAssetsIfMissing() {
		int inserted = insertSharedSeedAssets();
		if (inserted > 0) {
			log.info("Seeded {} shared media assets from classpath.", inserted);
		}
	}

	/** Returns catalog of all DB-backed built-in courses & package stats with installation status for current user. */
	@Transactional(readOnly = true)
	public List<BuiltinCourseCatalogDto> listBuiltinCatalogForCurrentUser() {
		String userId = AuthContext.requireUserId();
		List<UserCourseEntity> userCourses = courseRepository
				.findByOwnerUserIdOrderBySortOrderAscCreatedAtAsc(userId);
		Map<String, UserCourseEntity> ownedByCode = new HashMap<>();
		for (UserCourseEntity c : userCourses) {
			ownedByCode.put(c.getCode().toUpperCase(Locale.ROOT), c);
		}

		Map<String, Integer> pkgCountByCourse = new HashMap<>();
		Map<String, Integer> qCountByCourse = new HashMap<>();
		for (BuiltinPackageEntity bp : builtinPackageRepository.findAll()) {
			String code = bp.getCourse().toUpperCase(Locale.ROOT);
			pkgCountByCourse.merge(code, 1, Integer::sum);
			JsonNode qNode = jsonCodec.readTree(bp.getQuestionsJson());
			int qs = qNode.isArray() ? qNode.size() : 0;
			qCountByCourse.merge(code, qs, Integer::sum);
		}

		List<BuiltinCourseCatalogDto> catalog = new ArrayList<>();
		for (BuiltinCourseEntity bc : builtinCourseRepository.findAllByOrderBySortOrderAscCodeAsc()) {
			UserCourseEntity existing = ownedByCode.get(bc.getCode().toUpperCase(Locale.ROOT));
			catalog.add(new BuiltinCourseCatalogDto(
					bc.getCode(),
					bc.getSlug(),
					bc.getName(),
					parseSections(bc.getSectionsJson()),
					pkgCountByCourse.getOrDefault(bc.getCode().toUpperCase(Locale.ROOT), 0),
					qCountByCourse.getOrDefault(bc.getCode().toUpperCase(Locale.ROOT), 0),
					existing != null,
					existing != null && existing.isActive()
			));
		}
		return catalog;
	}

	@Transactional
	public InstallBuiltinsResult installBuiltinsForCurrentUser(List<String> requestedCodes) {
		String userId = AuthContext.requireUserId();
		return installBuiltinsForUser(userId, requestedCodes);
	}

	@Transactional
	public InstallBuiltinsResult installBuiltinsForUser(String userId, List<String> requestedCodes) {
		insertSharedSeedAssets();
		List<BuiltinCourseEntity> allBuiltins = builtinCourseRepository.findAllByOrderBySortOrderAscCodeAsc();

		Set<String> targetCodes = new HashSet<>();
		if (requestedCodes == null || requestedCodes.isEmpty()) {
			for (BuiltinCourseEntity bc : allBuiltins) {
				targetCodes.add(bc.getCode().toUpperCase(Locale.ROOT));
			}
		} else {
			for (String c : requestedCodes) {
				if (c != null && !c.isBlank()) {
					targetCodes.add(c.trim().toUpperCase(Locale.ROOT));
				}
			}
		}

		List<UserCourseEntity> existingCourses = courseRepository
				.findByOwnerUserIdOrderBySortOrderAscCreatedAtAsc(userId);
		Map<String, UserCourseEntity> ownedByCode = new HashMap<>();
		int maxSort = 0;
		for (UserCourseEntity c : existingCourses) {
			ownedByCode.put(c.getCode().toUpperCase(Locale.ROOT), c);
			maxSort = Math.max(maxSort, c.getSortOrder());
		}

		int coursesAdded = 0;
		int coursesActivated = 0;
		List<UserCourseEntity> toSaveCourses = new ArrayList<>();

		for (BuiltinCourseEntity bc : allBuiltins) {
			String code = bc.getCode().toUpperCase(Locale.ROOT);
			if (!targetCodes.contains(code)) continue;
			List<CourseSectionDto> builtinSecs = parseSections(bc.getSectionsJson());
			UserCourseEntity existing = ownedByCode.get(code);
			if (existing == null) {
				maxSort++;
				UserCourseEntity created = UserCourseEntity.builder()
						.id("crs-" + shortId())
						.ownerUserId(userId)
						.code(code)
						.slug(bc.getSlug())
						.name(bc.getName())
						.sectionsJson(bc.getSectionsJson())
						.active(true)
						.sortOrder(maxSort)
						.build();
				toSaveCourses.add(created);
				ownedByCode.put(code, created);
				coursesAdded++;
			} else {
				boolean changed = false;
				if (!existing.isActive()) {
					existing.setActive(true);
					coursesActivated++;
					changed = true;
				}
				String mergedSectionsJson = mergeSectionsJson(existing.getSectionsJson(), builtinSecs);
				if (!mergedSectionsJson.equals(existing.getSectionsJson())) {
					existing.setSectionsJson(mergedSectionsJson);
					changed = true;
				}
				if (changed) {
					toSaveCourses.add(existing);
				}
			}
		}
		if (!toSaveCourses.isEmpty()) {
			courseRepository.saveAll(toSaveCourses);
		}

		int packagesAdded = insertPackagesForUserAndCourses(userId, targetCodes);

		Set<String> builtinCodes = new HashSet<>();
		for (BuiltinCourseEntity bc : allBuiltins) {
			builtinCodes.add(bc.getCode().toUpperCase(Locale.ROOT));
		}

		List<CourseDto> updatedCourses = courseRepository
				.findByOwnerUserIdOrderBySortOrderAscCreatedAtAsc(userId)
				.stream()
				.map(e -> new CourseDto(
						e.getId(),
						e.getCode(),
						e.getSlug(),
						e.getName(),
						parseSections(e.getSectionsJson()),
						e.isActive(),
						builtinCodes.contains(e.getCode().toUpperCase(Locale.ROOT)),
						e.getSortOrder(),
						e.getCreatedAt(),
						e.getUpdatedAt()
				))
				.toList();

		log.info("Installed built-in catalog for user {}: +{} courses, {} reactivated, +{} packages.",
				userId, coursesAdded, coursesActivated, packagesAdded);
		return new InstallBuiltinsResult(coursesAdded, coursesActivated, packagesAdded, updatedCourses);
	}

	/** Owner-only: removes a course from the built-in catalog (does NOT delete users' personal data). */
	@Transactional
	public void removeBuiltinCourse(String code) {
		ownerPolicy.requireOwner();
		String clean = code == null ? "" : code.trim().toUpperCase(Locale.ROOT);
		if (clean.isEmpty()) return;
		builtinCourseRepository.deleteById(clean);
		List<BuiltinPackageEntity> pkgs = builtinPackageRepository.findByCourseIgnoreCaseOrderBySectionAscIdAsc(clean);
		if (!pkgs.isEmpty()) {
			builtinPackageRepository.deleteAll(pkgs);
		}
		log.info("Owner removed '{}' from built-in catalog ({} built-in packages removed).", clean, pkgs.size());
	}

	/** Resets ONLY the currently authenticated user's data back to a clean empty workspace. */
	@Transactional
	public void resetCurrentUserToSeedData() {
		String userId = AuthContext.requireUserId();
		log.info("Resetting Study Hub data for user {} to clean empty workspace...", userId);
		attemptRepository.deleteByOwnerUserId(userId);
		packageRepository.deleteByOwnerUserId(userId);
		courseRepository.deleteByOwnerUserId(userId);
		preferenceRepository.deleteByOwnerUserId(userId);
		attemptRepository.flush();
		packageRepository.flush();
		courseRepository.flush();
		preferenceRepository.flush();
		insertSharedSeedAssets();
	}

	private String ensureLeadingSection(String existingJson, CourseSectionDto leading) {
		List<CourseSectionDto> current = parseSections(existingJson);
		if (!current.isEmpty() && current.get(0).id().equalsIgnoreCase(leading.id())) {
			return existingJson;
		}
		List<CourseSectionDto> updated = new ArrayList<>();
		updated.add(leading);
		for (CourseSectionDto s : current) {
			if (!s.id().equalsIgnoreCase(leading.id())) {
				updated.add(s);
			}
		}
		return jsonCodec.write(updated);
	}

	private String mergeSectionsJson(String existingJson, List<CourseSectionDto> builtinSections) {
		Map<String, CourseSectionDto> merged = new LinkedHashMap<>();
		for (CourseSectionDto s : builtinSections) {
			merged.put(s.id().toLowerCase(Locale.ROOT), s);
		}
		for (CourseSectionDto s : parseSections(existingJson)) {
			merged.putIfAbsent(s.id().toLowerCase(Locale.ROOT), s);
		}
		return jsonCodec.write(new ArrayList<>(merged.values()));
	}

	private List<CourseSectionDto> parseSections(String json) {
		List<CourseSectionDto> sections = new ArrayList<>();
		JsonNode arr = jsonCodec.readTree(json);
		if (arr.isArray()) {
			for (JsonNode n : arr) {
				String sid = n.path("id").asString("").trim();
				String slabel = n.path("label").asString("").trim();
				if (!sid.isEmpty() && !slabel.isEmpty()) {
					sections.add(new CourseSectionDto(sid, slabel));
				}
			}
		}
		return sections;
	}

	private int insertPackagesForUserAndCourses(String userId, Set<String> allowedCourses) {
		String userPrefix = userId.length() > 12 ? userId.substring(4, 12) : userId;

		Set<String> existingPkgIds = new HashSet<>();
		for (PracticePackageEntity p : packageRepository.findByOwnerUserIdOrderByCourseAscSectionAscCreatedAtAsc(userId)) {
			existingPkgIds.add(p.getId());
		}

		List<PracticePackageEntity> toInsert = new ArrayList<>();
		for (BuiltinPackageEntity bp : builtinPackageRepository.findAllByOrderByCourseAscSectionAscIdAsc()) {
			String course = bp.getCourse().toUpperCase(Locale.ROOT);
			if (!allowedCourses.contains(course)) continue;
			String scopedId = userPrefix + "--" + bp.getId();
			if (scopedId.length() > 128) {
				scopedId = scopedId.substring(0, 128);
			}
			if (existingPkgIds.contains(scopedId)) continue;
			existingPkgIds.add(scopedId);

			toInsert.add(PracticePackageEntity.builder()
					.id(scopedId)
					.ownerUserId(userId)
					.course(course)
					.section(bp.getSection().toLowerCase(Locale.ROOT))
					.title(bp.getTitle())
					.description(bp.getDescription())
					.suggestedMinutes(bp.getSuggestedMinutes())
					.topicsJson(bp.getTopicsJson())
					.difficulty(bp.getDifficulty())
					.allowOpenBook(bp.isAllowOpenBook())
					.cheatSheet(bp.getCheatSheet())
					.questionsJson(bp.getQuestionsJson())
					.seed(true)
					.build());
		}
		if (!toInsert.isEmpty()) {
			packageRepository.saveAll(toInsert);
		}
		return toInsert.size();
	}

	private int insertSharedSeedAssets() {
		try {
			PathMatchingResourcePatternResolver resolver = new PathMatchingResourcePatternResolver();
			Resource[] resources = resolver.getResources("classpath*:seed/assets/*");
			List<MediaAssetEntity> assets = new ArrayList<>();
			for (Resource res : resources) {
				String filename = res.getFilename();
				if (filename == null || filename.isBlank() || !res.isReadable()) continue;
				if (assetRepository.findByOwnerUserIdIsNullAndName(filename).isPresent()) continue;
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
		String lower = filename.toLowerCase(Locale.ROOT);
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
