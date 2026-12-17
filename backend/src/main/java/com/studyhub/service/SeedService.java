package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.auth.OwnerPolicy;
import com.studyhub.common.JsonCodec;
import com.studyhub.dto.CourseDtos.BuiltinCourseCatalogDto;
import com.studyhub.dto.CourseDtos.CourseDto;
import com.studyhub.dto.CourseDtos.CourseSectionDto;
import com.studyhub.dto.CourseDtos.InstallBuiltinsResult;
import com.studyhub.model.AppPreferenceEntity;
import com.studyhub.model.BuiltinCourseEntity;
import com.studyhub.model.BuiltinPackageEntity;
import com.studyhub.model.MediaAssetEntity;
import com.studyhub.model.PracticePackageEntity;
import com.studyhub.model.UserCourseEntity;
import com.studyhub.model.UserEntity;
import com.studyhub.repository.AppPreferenceRepository;
import com.studyhub.repository.BuiltinCourseRepository;
import com.studyhub.repository.BuiltinPackageRepository;
import com.studyhub.repository.MediaAssetRepository;
import com.studyhub.repository.PracticePackageRepository;
import com.studyhub.repository.QuizAttemptRepository;
import com.studyhub.repository.UserCourseRepository;
import com.studyhub.repository.UserRepository;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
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
							new CourseSectionDto("latihan-uas", "Latihan UAS (Full Naskah)"),
							new CourseSectionDto("latihan-uas-materi", "Latihan UAS per Materi"),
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
							new CourseSectionDto("tenses", "Tenses"),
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

	private static final String SYSTEM_USER_ID = "__system__";
	private static final String OWNER_ONLY_SEED_PATH = "seed/owner_packages.json";
	private static final String SCORING_V2_NOTICE_KEY = "announcement-scoring-v2";
	private static final String SCORING_V2_SEEDED_KEY = "release-notice-scoring-v2-seeded";
	private static final Set<String> RETIRED_PACKAGE_IDS = Set.of(
			"jarkom-latihan-4-gabungan-1",
			"jarkom-latihan-5-gabungan-2",
			"jarkom-latihan-6-ospf-dijkstra-delay",
			"jarkom-latihan-7-nat-wireshark-crc",
			"jarkom-latihan-8-security-rsa-rot-notasi"
	);

	private final BuiltinCourseRepository builtinCourseRepository;
	private final BuiltinPackageRepository builtinPackageRepository;
	private final PracticePackageRepository packageRepository;
	private final QuizAttemptRepository attemptRepository;
	private final MediaAssetRepository assetRepository;
	private final AppPreferenceRepository preferenceRepository;
	private final UserCourseRepository courseRepository;
	private final UserRepository userRepository;
	private final OwnerPolicy ownerPolicy;
	private final JsonCodec jsonCodec;

	/** Called on startup: seeds & safely upgrades DB-backed built-in courses and packages from classpath. */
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
					String ensured = ensureEnglishSections(ec.getSectionsJson());
					if (!ensured.equals(ec.getSectionsJson())) {
						ec.setSectionsJson(ensured);
						builtinCourseRepository.save(ec);
					}
				});
			} else if ("KASDAD".equals(spec.code())) {
				builtinCourseRepository.findById("KASDAD").ifPresent(kc -> {
					String ensured = ensureKasdadSections(kc.getSectionsJson());
					if (!ensured.equals(kc.getSectionsJson())) {
						kc.setSectionsJson(ensured);
						builtinCourseRepository.save(kc);
					}
				});
			}
		}

		Set<String> activeBuiltinCourses = new HashSet<>();
		for (BuiltinCourseEntity bc : builtinCourseRepository.findAll()) {
			activeBuiltinCourses.add(bc.getCode().toUpperCase(Locale.ROOT));
		}

		Map<String, BuiltinPackageEntity> existingById = new HashMap<>();
		for (BuiltinPackageEntity bp : builtinPackageRepository.findAll()) {
			existingById.put(bp.getId(), bp);
		}

		int pkgsAdded = 0;
		int pkgsUpgraded = 0;
		int pkgsRetired = 0;
		Set<String> addedIds = new HashSet<>();
		Map<String, BuiltinPackageEntity> upgradedById = new HashMap<>();

		for (String retiredId : RETIRED_PACKAGE_IDS) {
			BuiltinPackageEntity obsolete = existingById.remove(retiredId);
			if (obsolete != null) {
				builtinPackageRepository.delete(obsolete);
				pkgsRetired++;
			}
		}

		JsonNode packagesNode = readClasspathJson("seed/packages.json");
		List<BuiltinPackageEntity> batch = new ArrayList<>();
		if (packagesNode.isArray()) {
			for (JsonNode node : packagesNode) {
				String id = node.path("id").asString("").trim();
				String course = node.path("course").asString("").trim().toUpperCase(Locale.ROOT);
				if (id.isEmpty() || !activeBuiltinCourses.contains(course)) continue;

				String section = node.path("section").asString("").toLowerCase(Locale.ROOT);
				String title = node.path("title").asString("");
				String desc = node.path("description").asString("");
				int minutes = Math.max(1, node.path("suggestedMinutes").asInt(30));
				String topicsJson = jsonCodec.write(node.path("topics"));
				String difficulty = node.path("difficulty").asString("medium");
				boolean openBook = node.path("allowOpenBook").asBoolean(false);
				String cheatSheet = node.hasNonNull("cheatSheet") ? node.path("cheatSheet").asString() : null;
				JsonNode qNode = node.path("questions");
				String questionsJson = jsonCodec.write(qNode);
				int seedQCount = qNode.isArray() ? qNode.size() : 0;

				BuiltinPackageEntity existing = existingById.get(id);
				if (existing == null) {
					BuiltinPackageEntity created = BuiltinPackageEntity.builder()
							.id(id)
							.course(course)
							.section(section)
							.title(title)
							.description(desc)
							.suggestedMinutes(minutes)
							.topicsJson(topicsJson)
							.difficulty(difficulty)
							.allowOpenBook(openBook)
							.cheatSheet(cheatSheet)
							.questionsJson(questionsJson)
							.build();
					batch.add(created);
					existingById.put(id, created);
					addedIds.add(id);
					pkgsAdded++;
				} else {
					JsonNode existingQ = jsonCodec.readTree(existing.getQuestionsJson());
					int existingQCount = existingQ.isArray() ? existingQ.size() : 0;
					boolean titleRenameFix =
							existing.getTitle().startsWith("Latihan SCELE ") && title.startsWith("Latihan Generated ");
					boolean contentUpgrade =
							("tenses".equals(section)
									|| id.startsWith("jarkom-bab-security-")
									|| id.startsWith("jarkom-to-uas-")
									|| id.startsWith("jarkom-kuis-")
									|| id.startsWith("jarkom-uas-")
									|| id.startsWith("jarkom-latihan-")
									|| id.startsWith("kasdad-uas-")
									|| id.startsWith("kasdad-latihan-")
									|| id.equals("kasdad-ws3-regression")
									|| id.startsWith("kasdad-ws-"))
									&& (!qNode.equals(existingQ)
											|| !title.equals(existing.getTitle())
											|| !desc.equals(existing.getDescription()));
					if (seedQCount > existingQCount || titleRenameFix || contentUpgrade) {
						existing.setTitle(title);
						existing.setDescription(desc);
						existing.setSuggestedMinutes(minutes);
						existing.setTopicsJson(topicsJson);
						existing.setDifficulty(difficulty);
						existing.setAllowOpenBook(openBook);
						existing.setCheatSheet(cheatSheet);
						existing.setQuestionsJson(questionsJson);
						batch.add(existing);
						upgradedById.put(id, existing);
						pkgsUpgraded++;
					}
				}
			}
		}
		if (!batch.isEmpty()) {
			builtinPackageRepository.saveAll(batch);
		}

		// Ensure existing users' ENGLISH courses have 'performance' & 'tenses' and sync new/upgraded built-in packages
		Map<String, Set<String>> enrolledCoursesByUser = new HashMap<>();
		for (UserCourseEntity uc : courseRepository.findAll()) {
			enrolledCoursesByUser
					.computeIfAbsent(uc.getOwnerUserId(), k -> new HashSet<>())
					.add(uc.getCode().toUpperCase(Locale.ROOT));
			if ("ENGLISH".equalsIgnoreCase(uc.getCode())) {
				String ensured = ensureEnglishSections(uc.getSectionsJson());
				if (!ensured.equals(uc.getSectionsJson())) {
					uc.setSectionsJson(ensured);
					courseRepository.save(uc);
				}
			} else if ("KASDAD".equalsIgnoreCase(uc.getCode())) {
				String ensured = ensureKasdadSections(uc.getSectionsJson());
				if (!ensured.equals(uc.getSectionsJson())) {
					uc.setSectionsJson(ensured);
					courseRepository.save(uc);
				}
			}
		}

		if (!addedIds.isEmpty() || !upgradedById.isEmpty()) {
			for (Map.Entry<String, Set<String>> entry : enrolledCoursesByUser.entrySet()) {
				String userId = entry.getKey();
				Set<String> userCourses = entry.getValue();
				String userPrefix = userId.length() > 12 ? userId.substring(4, 12) : userId;

				if (!addedIds.isEmpty()) {
					insertPackagesForUserAndCourses(userId, userCourses);
				}
				if (!upgradedById.isEmpty()) {
					List<PracticePackageEntity> userUpgrades = new ArrayList<>();
					for (Map.Entry<String, BuiltinPackageEntity> up : upgradedById.entrySet()) {
						BuiltinPackageEntity bp = up.getValue();
						if (!userCourses.contains(bp.getCourse().toUpperCase(Locale.ROOT))) continue;
						String scopedId = userPrefix + "--" + bp.getId();
						if (scopedId.length() > 128) scopedId = scopedId.substring(0, 128);
						packageRepository.findByIdAndOwnerUserId(scopedId, userId).ifPresent(pp -> {
							if (pp.isSeed()) {
								pp.setTitle(bp.getTitle());
								pp.setDescription(bp.getDescription());
								pp.setSuggestedMinutes(bp.getSuggestedMinutes());
								pp.setTopicsJson(bp.getTopicsJson());
								pp.setDifficulty(bp.getDifficulty());
								pp.setAllowOpenBook(bp.isAllowOpenBook());
								pp.setCheatSheet(bp.getCheatSheet());
								pp.setQuestionsJson(bp.getQuestionsJson());
								userUpgrades.add(pp);
							}
						});
					}
					if (!userUpgrades.isEmpty()) {
						packageRepository.saveAll(userUpgrades);
					}
				}
			}
		}

		if (!RETIRED_PACKAGE_IDS.isEmpty()) {
			int userRetired = 0;
			for (UserEntity user : userRepository.findAll()) {
				String userId = user.getId();
				String userPrefix = userId.length() > 12 ? userId.substring(4, 12) : userId;
				for (String retiredId : RETIRED_PACKAGE_IDS) {
					String scopedId = userPrefix + "--" + retiredId;
					if (scopedId.length() > 128) scopedId = scopedId.substring(0, 128);
					var found = packageRepository.findByIdAndOwnerUserId(scopedId, userId);
					if (found.isPresent()) {
						PracticePackageEntity pp = found.get();
						attemptRepository.deleteByOwnerUserIdAndPackageId(userId, pp.getId());
						packageRepository.delete(pp);
						userRetired++;
					}
				}
			}
			if (userRetired > 0) {
				log.info("Removed {} retired built-in package copy/copies from user workspaces.", userRetired);
			}
		}

		if (coursesAdded > 0 || pkgsAdded > 0 || pkgsUpgraded > 0 || pkgsRetired > 0) {
			log.info("Synced DB built-in catalog: +{} courses, +{} new packages, {} upgraded packages, -{} retired packages.",
					coursesAdded, pkgsAdded, pkgsUpgraded, pkgsRetired);
		}

		syncOwnerOnlyPackages();
		seedScoringV2ReleaseNoticeForExistingUsers();
	}

	/**
	 * Marks every user already registered at the time this release boots so they see
	 * a one-time persistent update modal explaining the new practice scoring rules.
	 * New users who register after this deploy never receive this notice.
	 */
	private void seedScoringV2ReleaseNoticeForExistingUsers() {
		if (preferenceRepository.findByOwnerUserIdAndPrefKey(SYSTEM_USER_ID, SCORING_V2_SEEDED_KEY).isPresent()) {
			return;
		}
		List<UserEntity> existingUsers = userRepository.findAll();
		List<AppPreferenceEntity> toSave = new ArrayList<>();
		for (UserEntity user : existingUsers) {
			if (preferenceRepository.findByOwnerUserIdAndPrefKey(user.getId(), SCORING_V2_NOTICE_KEY).isEmpty()) {
				toSave.add(AppPreferenceEntity.builder()
						.id(user.getId() + "::" + SCORING_V2_NOTICE_KEY)
						.ownerUserId(user.getId())
						.prefKey(SCORING_V2_NOTICE_KEY)
						.prefValueJson("{\"dismissed\":false}")
						.build());
			}
		}
		toSave.add(AppPreferenceEntity.builder()
				.id(SYSTEM_USER_ID + "::" + SCORING_V2_SEEDED_KEY)
				.ownerUserId(SYSTEM_USER_ID)
				.prefKey(SCORING_V2_SEEDED_KEY)
				.prefValueJson(jsonCodec.write(Map.of(
						"seededAt", Instant.now().toString(),
						"notifiedUsers", existingUsers.size())))
				.build());
		preferenceRepository.saveAll(toSave);
		log.info("Queued one-time scoring-v2 update notice for {} existing user(s).", existingUsers.size());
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
		boolean isOwnerUser = userRepository.findById(userId)
				.map(u -> ownerPolicy.isOwner(u.getUsername()))
				.orElse(false);
		if (isOwnerUser) {
			packagesAdded += syncOwnerOnlyPackagesForOwner(userId, targetCodes);
		}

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

	private String ensureEnglishSections(String existingJson) {
		List<CourseSectionDto> current = parseSections(existingJson);
		List<CourseSectionDto> updated = new ArrayList<>();
		boolean hasPerformance = false;
		boolean hasTenses = false;
		for (CourseSectionDto s : current) {
			if ("performance".equalsIgnoreCase(s.id())) hasPerformance = true;
			if ("tenses".equalsIgnoreCase(s.id())) hasTenses = true;
		}
		if (!hasPerformance) {
			updated.add(new CourseSectionDto("performance", "Performance"));
		}
		for (CourseSectionDto s : current) {
			if ("performance".equalsIgnoreCase(s.id()) && !updated.isEmpty()) continue;
			updated.add(s);
			if (!hasTenses && "grammar".equalsIgnoreCase(s.id())) {
				updated.add(new CourseSectionDto("tenses", "Tenses"));
				hasTenses = true;
			}
		}
		if (!hasTenses) {
			updated.add(new CourseSectionDto("tenses", "Tenses"));
		}
		String result = jsonCodec.write(updated);
		return result.equals(existingJson) ? existingJson : result;
	}

	private String ensureKasdadSections(String existingJson) {
		List<CourseSectionDto> current = parseSections(existingJson);
		List<CourseSectionDto> updated = new ArrayList<>();
		boolean hasUasMateri = current.stream().anyMatch(s -> "latihan-uas-materi".equalsIgnoreCase(s.id()));
		boolean inserted = false;
		for (CourseSectionDto s : current) {
			if ("latihan-uas".equalsIgnoreCase(s.id()) && "Latihan UAS".equalsIgnoreCase(s.label())) {
				updated.add(new CourseSectionDto(s.id(), "Latihan UAS (Full Naskah)"));
			} else {
				updated.add(s);
			}
			if (!hasUasMateri && !inserted && "latihan-uas".equalsIgnoreCase(s.id())) {
				updated.add(new CourseSectionDto("latihan-uas-materi", "Latihan UAS per Materi"));
				inserted = true;
			}
		}
		if (!hasUasMateri && !inserted) {
			updated.add(0, new CourseSectionDto("latihan-uas-materi", "Latihan UAS per Materi"));
		}
		String result = jsonCodec.write(updated);
		return result.equals(existingJson) ? existingJson : result;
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

	private JsonNode readOptionalClasspathJson(String path) {
		ClassPathResource resource = new ClassPathResource(path);
		if (!resource.exists()) {
			return null;
		}
		return readClasspathJson(path);
	}

	/**
	 * Syncs private packages from seed/owner_packages.json exclusively into the configured
	 * owner's workspace (e.g. omarmaknoon). Never written to builtin_packages and defensively
	 * purged from any non-owner user workspace.
	 */
	private void syncOwnerOnlyPackages() {
		JsonNode ownerNodes = readOptionalClasspathJson(OWNER_ONLY_SEED_PATH);
		if (ownerNodes == null || !ownerNodes.isArray() || ownerNodes.isEmpty()) {
			return;
		}

		Set<String> ownerOnlyIds = new HashSet<>();
		for (JsonNode node : ownerNodes) {
			String id = node.path("id").asString("").trim();
			if (!id.isEmpty()) {
				ownerOnlyIds.add(id);
			}
		}
		if (ownerOnlyIds.isEmpty()) {
			return;
		}

		// Guarantee owner-only packages never leak into the public built-in catalog
		for (String id : ownerOnlyIds) {
			if (builtinPackageRepository.existsById(id)) {
				builtinPackageRepository.deleteById(id);
			}
		}

		int syncedForOwner = 0;
		int purgedFromNonOwners = 0;
		for (UserEntity user : userRepository.findAll()) {
			String userId = user.getId();
			if (ownerPolicy.isOwner(user.getUsername())) {
				Set<String> ownerCourses = new HashSet<>();
				for (UserCourseEntity uc : courseRepository.findByOwnerUserIdOrderBySortOrderAscCreatedAtAsc(userId)) {
					ownerCourses.add(uc.getCode().toUpperCase(Locale.ROOT));
				}
				syncedForOwner += syncOwnerOnlyPackagesForOwner(userId, ownerCourses, ownerNodes);
			} else {
				String userPrefix = userId.length() > 12 ? userId.substring(4, 12) : userId;
				for (String id : ownerOnlyIds) {
					String scopedId = userPrefix + "--" + id;
					if (scopedId.length() > 128) scopedId = scopedId.substring(0, 128);
					var leak = packageRepository.findByIdAndOwnerUserId(scopedId, userId);
					if (leak.isPresent()) {
						attemptRepository.deleteByOwnerUserIdAndPackageId(userId, leak.get().getId());
						packageRepository.delete(leak.get());
						purgedFromNonOwners++;
					}
				}
			}
		}

		if (syncedForOwner > 0 || purgedFromNonOwners > 0) {
			log.info("Synced owner-only packages for '{}': {} created/updated, {} purged from non-owners.",
					ownerPolicy.getOwnerUsername(), syncedForOwner, purgedFromNonOwners);
		}
	}

	private int syncOwnerOnlyPackagesForOwner(String ownerUserId, Set<String> allowedCourses) {
		JsonNode ownerNodes = readOptionalClasspathJson(OWNER_ONLY_SEED_PATH);
		if (ownerNodes == null || !ownerNodes.isArray() || ownerNodes.isEmpty()) {
			return 0;
		}
		return syncOwnerOnlyPackagesForOwner(ownerUserId, allowedCourses, ownerNodes);
	}

	private int syncOwnerOnlyPackagesForOwner(String ownerUserId, Set<String> allowedCourses, JsonNode ownerNodes) {
		String userPrefix = ownerUserId.length() > 12 ? ownerUserId.substring(4, 12) : ownerUserId;
		List<PracticePackageEntity> toSave = new ArrayList<>();
		int changed = 0;

		for (JsonNode node : ownerNodes) {
			String id = node.path("id").asString("").trim();
			String course = node.path("course").asString("").trim().toUpperCase(Locale.ROOT);
			if (id.isEmpty() || !allowedCourses.contains(course)) continue;

			String scopedId = userPrefix + "--" + id;
			if (scopedId.length() > 128) scopedId = scopedId.substring(0, 128);

			String section = node.path("section").asString("").toLowerCase(Locale.ROOT);
			String title = node.path("title").asString("");
			String desc = node.path("description").asString("");
			int minutes = Math.max(1, node.path("suggestedMinutes").asInt(30));
			String topicsJson = jsonCodec.write(node.path("topics"));
			String difficulty = node.path("difficulty").asString("medium");
			boolean openBook = node.path("allowOpenBook").asBoolean(false);
			String cheatSheet = node.hasNonNull("cheatSheet") ? node.path("cheatSheet").asString() : null;
			JsonNode qNode = node.path("questions");
			String questionsJson = jsonCodec.write(qNode);

			PracticePackageEntity existing = packageRepository.findByIdAndOwnerUserId(scopedId, ownerUserId).orElse(null);
			if (existing == null) {
				toSave.add(PracticePackageEntity.builder()
						.id(scopedId)
						.ownerUserId(ownerUserId)
						.course(course)
						.section(section)
						.title(title)
						.description(desc)
						.suggestedMinutes(minutes)
						.topicsJson(topicsJson)
						.difficulty(difficulty)
						.allowOpenBook(openBook)
						.cheatSheet(cheatSheet)
						.questionsJson(questionsJson)
						.seed(false)
						.build());
				changed++;
			} else {
				JsonNode existingQ = jsonCodec.readTree(existing.getQuestionsJson());
				if (!qNode.equals(existingQ)
						|| !title.equals(existing.getTitle())
						|| !desc.equals(existing.getDescription())
						|| !section.equalsIgnoreCase(existing.getSection())) {
					existing.setCourse(course);
					existing.setSection(section);
					existing.setTitle(title);
					existing.setDescription(desc);
					existing.setSuggestedMinutes(minutes);
					existing.setTopicsJson(topicsJson);
					existing.setDifficulty(difficulty);
					existing.setAllowOpenBook(openBook);
					existing.setCheatSheet(cheatSheet);
					existing.setQuestionsJson(questionsJson);
					existing.setSeed(false);
					toSave.add(existing);
					changed++;
				}
			}
		}

		if (!toSave.isEmpty()) {
			packageRepository.saveAll(toSave);
		}
		return changed;
	}
}
