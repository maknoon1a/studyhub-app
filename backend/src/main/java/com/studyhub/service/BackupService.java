package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.common.JsonCodec;
import com.studyhub.model.AppPreferenceEntity;
import com.studyhub.model.MediaAssetEntity;
import com.studyhub.model.PracticePackageEntity;
import com.studyhub.model.QuizAttemptEntity;
import com.studyhub.model.UserCourseEntity;
import com.studyhub.repository.AppPreferenceRepository;
import com.studyhub.repository.MediaAssetRepository;
import com.studyhub.repository.PracticePackageRepository;
import com.studyhub.repository.QuizAttemptRepository;
import com.studyhub.repository.UserCourseRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class BackupService {

	private final PracticePackageRepository packageRepository;
	private final QuizAttemptRepository attemptRepository;
	private final MediaAssetRepository assetRepository;
	private final AppPreferenceRepository preferenceRepository;
	private final UserCourseRepository courseRepository;
	private final JsonCodec jsonCodec;

	@Transactional(readOnly = true)
	public Map<String, Object> exportBackup() {
		return exportBackupForUser(AuthContext.requireUserId());
	}

	@Transactional(readOnly = true)
	public Map<String, Object> exportBackupForUser(String userId) {

		List<Map<String, Object>> courses = courseRepository
				.findByOwnerUserIdOrderBySortOrderAscCreatedAtAsc(userId)
				.stream()
				.map(c -> {
					Map<String, Object> m = new LinkedHashMap<>();
					m.put("id", c.getId());
					m.put("code", c.getCode());
					m.put("slug", c.getSlug());
					m.put("name", c.getName());
					m.put("sections", jsonCodec.readTree(c.getSectionsJson()));
					m.put("active", c.isActive());
					m.put("sortOrder", c.getSortOrder());
					return m;
				})
				.toList();

		List<Map<String, Object>> packages = packageRepository
				.findByOwnerUserIdOrderByCourseAscSectionAscCreatedAtAsc(userId)
				.stream()
				.map(p -> {
					Map<String, Object> m = new LinkedHashMap<>();
					m.put("id", p.getId());
					m.put("course", p.getCourse());
					m.put("section", p.getSection());
					m.put("title", p.getTitle());
					m.put("description", p.getDescription());
					m.put("suggestedMinutes", p.getSuggestedMinutes());
					m.put("topics", jsonCodec.readStringList(p.getTopicsJson()));
					m.put("difficulty", p.getDifficulty());
					m.put("allowOpenBook", p.isAllowOpenBook());
					m.put("cheatSheet", p.getCheatSheet());
					m.put("questions", jsonCodec.readTree(p.getQuestionsJson()));
					m.put("seed", p.isSeed());
					m.put("createdAt", p.getCreatedAt());
					m.put("updatedAt", p.getUpdatedAt());
					return m;
				})
				.toList();

		List<Map<String, Object>> attempts = attemptRepository
				.findByOwnerUserIdOrderByUpdatedAtDesc(userId)
				.stream()
				.map(a -> {
					Map<String, Object> m = new LinkedHashMap<>();
					m.put("id", a.getId());
					m.put("packageId", a.getPackageId());
					m.put("course", a.getCourse());
					m.put("section", a.getSection());
					m.put("status", a.getStatus());
					m.put("sourceAttemptId", a.getSourceAttemptId());
					m.put("questionOrder", jsonCodec.readStringList(a.getQuestionOrderJson()));
					m.put("optionOrders", jsonCodec.readTree(a.getOptionOrdersJson()));
					m.put("config", jsonCodec.readTree(a.getConfigJson()));
					m.put("startedAt", a.getStartedAt());
					m.put("endsAt", a.getEndsAt());
					m.put("pausedAt", a.getPausedAt());
					m.put("totalPausedMs", a.getTotalPausedMs());
					m.put("submittedAt", a.getSubmittedAt());
					m.put("elapsedSeconds", a.getElapsedSeconds());
					m.put("currentIndex", a.getCurrentIndex());
					m.put("answers", jsonCodec.readTree(a.getAnswersJson()));
					m.put("flags", jsonCodec.readStringList(a.getFlagsJson()));
					m.put("scratchpad", jsonCodec.readTree(a.getScratchpadJson()));
					m.put("selfGrades", jsonCodec.readTree(a.getSelfGradesJson()));
					m.put("scoreEarned", a.getScoreEarned());
					m.put("scoreMax", a.getScoreMax());
					m.put("scoreBreakdown", a.getScoreBreakdownJson() != null ? jsonCodec.readTree(a.getScoreBreakdownJson()) : null);
					m.put("revision", a.getRevision());
					m.put("updatedAt", a.getUpdatedAt());
					return m;
				})
				.toList();

		Map<String, JsonNode> preferences = new LinkedHashMap<>();
		for (AppPreferenceEntity pref : preferenceRepository.findByOwnerUserId(userId)) {
			preferences.put(pref.getPrefKey(), jsonCodec.readTree(pref.getPrefValueJson()));
		}

		List<Map<String, Object>> assets = assetRepository.findByOwnerUserId(userId).stream()
				.map(a -> {
					Map<String, Object> m = new LinkedHashMap<>();
					m.put("id", a.getId());
					m.put("name", a.getName());
					m.put("mimeType", a.getMimeType());
					m.put("sizeBytes", a.getSizeBytes());
					m.put("dataBase64", Base64.getEncoder().encodeToString(a.getData()));
					m.put("createdAt", a.getCreatedAt());
					return m;
				})
				.toList();

		Map<String, Object> envelope = new LinkedHashMap<>();
		envelope.put("schemaVersion", 2);
		envelope.put("app", "study-hub");
		envelope.put("exportedAt", Instant.now().toString());
		envelope.put("courses", courses);
		envelope.put("packages", packages);
		envelope.put("attempts", attempts);
		envelope.put("preferences", preferences);
		envelope.put("assets", assets);
		return envelope;
	}

	@Transactional
	public Map<String, Integer> restoreBackup(JsonNode root) {
		String userId = AuthContext.requireUserId();
		if (root == null || !root.isObject()) {
			throw new IllegalArgumentException("Invalid backup file format (expected a JSON object).");
		}
		if (!root.has("packages")) {
			throw new IllegalArgumentException("Backup file is missing the required 'packages' field.");
		}

		// Clear ONLY current user's records inside one transaction
		attemptRepository.deleteByOwnerUserId(userId);
		packageRepository.deleteByOwnerUserId(userId);
		preferenceRepository.deleteByOwnerUserId(userId);
		assetRepository.deleteByOwnerUserId(userId);
		if (root.has("courses") && root.path("courses").isArray() && !root.path("courses").isEmpty()) {
			courseRepository.deleteByOwnerUserId(userId);
			courseRepository.flush();
			List<UserCourseEntity> courses = new ArrayList<>();
			int order = 1;
			for (JsonNode n : root.path("courses")) {
				String code = n.path("code").asString("").trim().toUpperCase();
				String slug = n.path("slug").asString(code.toLowerCase()).trim().toLowerCase();
				String name = n.path("name").asString(code).trim();
				if (code.isEmpty()) continue;
				courses.add(UserCourseEntity.builder()
						.id("crs-" + shortId())
						.ownerUserId(userId)
						.code(code)
						.slug(slug)
						.name(name)
						.sectionsJson(jsonCodec.write(n.has("sections") ? n.path("sections") : List.of()))
						.active(n.path("active").asBoolean(true))
						.sortOrder(n.path("sortOrder").asInt(order++))
						.build());
			}
			courseRepository.saveAll(courses);
		}
		attemptRepository.flush();
		packageRepository.flush();
		preferenceRepository.flush();
		assetRepository.flush();

		String userPrefix = userId.length() > 12 ? userId.substring(4, 12) : userId;
		Map<String, String> pkgIdRemap = new LinkedHashMap<>();

		List<PracticePackageEntity> packages = new ArrayList<>();
		JsonNode pkgArr = root.path("packages");
		if (pkgArr.isArray()) {
			for (JsonNode n : pkgArr) {
				String rawId = nonBlank(n.path("id").asString(""), "pkg-" + shortId());
				String scopedId = rawId.startsWith(userPrefix + "--") ? rawId : userPrefix + "--" + rawId;
				if (scopedId.length() > 128) scopedId = scopedId.substring(0, 128);
				pkgIdRemap.put(rawId, scopedId);
				packages.add(PracticePackageEntity.builder()
						.id(scopedId)
						.ownerUserId(userId)
						.course(n.path("course").asString("UMUM").toUpperCase())
						.section(n.path("section").asString("latihan-scele").toLowerCase())
						.title(n.path("title").asString("Paket Tanpa Judul"))
						.description(n.path("description").asString(""))
						.suggestedMinutes(Math.max(1, n.path("suggestedMinutes").asInt(30)))
						.topicsJson(jsonCodec.write(n.has("topics") ? n.path("topics") : List.of()))
						.difficulty(n.path("difficulty").asString("medium"))
						.allowOpenBook(n.path("allowOpenBook").asBoolean(false))
						.cheatSheet(n.hasNonNull("cheatSheet") ? n.path("cheatSheet").asString() : null)
						.questionsJson(jsonCodec.write(n.path("questions")))
						.seed(n.path("seed").asBoolean(false))
						.build());
			}
		}
		packageRepository.saveAll(packages);

		List<QuizAttemptEntity> attempts = new ArrayList<>();
		JsonNode attArr = root.path("attempts");
		if (attArr.isArray()) {
			for (JsonNode n : attArr) {
				String rawPkgId = n.path("packageId").asString("");
				String mappedPkgId = pkgIdRemap.getOrDefault(rawPkgId, rawPkgId);
				attempts.add(QuizAttemptEntity.builder()
						.id("att-" + shortId())
						.ownerUserId(userId)
						.packageId(mappedPkgId)
						.course(n.path("course").asString("UMUM").toUpperCase())
						.section(n.path("section").asString("latihan-scele").toLowerCase())
						.status(n.path("status").asString("SUBMITTED"))
						.sourceAttemptId(n.hasNonNull("sourceAttemptId") ? n.path("sourceAttemptId").asString() : null)
						.questionOrderJson(jsonCodec.write(n.has("questionOrder") ? n.path("questionOrder") : List.of()))
						.optionOrdersJson(jsonCodec.write(n.has("optionOrders") ? n.path("optionOrders") : Map.of()))
						.configJson(jsonCodec.write(n.has("config") ? n.path("config") : Map.of()))
						.startedAt(parseInstant(n.path("startedAt"), Instant.now()))
						.endsAt(parseInstant(n.path("endsAt"), null))
						.pausedAt(parseInstant(n.path("pausedAt"), null))
						.totalPausedMs(Math.max(0L, n.path("totalPausedMs").asLong(0L)))
						.submittedAt(parseInstant(n.path("submittedAt"), null))
						.elapsedSeconds(Math.max(0, n.path("elapsedSeconds").asInt(0)))
						.currentIndex(Math.max(0, n.path("currentIndex").asInt(0)))
						.answersJson(jsonCodec.write(n.has("answers") ? n.path("answers") : Map.of()))
						.flagsJson(jsonCodec.write(n.has("flags") ? n.path("flags") : List.of()))
						.scratchpadJson(jsonCodec.write(n.has("scratchpad") ? n.path("scratchpad") : Map.of()))
						.selfGradesJson(jsonCodec.write(n.has("selfGrades") ? n.path("selfGrades") : Map.of()))
						.scoreEarned(n.hasNonNull("scoreEarned") ? n.path("scoreEarned").asDouble() : null)
						.scoreMax(n.hasNonNull("scoreMax") ? n.path("scoreMax").asDouble() : null)
						.scoreBreakdownJson(n.hasNonNull("scoreBreakdown") ? jsonCodec.write(n.path("scoreBreakdown")) : null)
						.revision(Math.max(1, n.path("revision").asInt(1)))
						.build());
			}
		}
		attemptRepository.saveAll(attempts);

		List<AppPreferenceEntity> prefs = new ArrayList<>();
		JsonNode prefObj = root.path("preferences");
		if (prefObj.isObject()) {
			for (Map.Entry<String, JsonNode> entry : prefObj.properties()) {
				prefs.add(AppPreferenceEntity.builder()
						.id(userId + "::" + entry.getKey())
						.ownerUserId(userId)
						.prefKey(entry.getKey())
						.prefValueJson(jsonCodec.write(entry.getValue()))
						.build());
			}
		}
		preferenceRepository.saveAll(prefs);

		List<MediaAssetEntity> assets = new ArrayList<>();
		JsonNode assetArr = root.path("assets");
		if (assetArr.isArray()) {
			for (JsonNode n : assetArr) {
				String name = n.path("name").asString("").trim();
				String b64 = n.path("dataBase64").asString("");
				if (name.isEmpty() || b64.isEmpty()) continue;
				if (assetRepository.findByOwnerUserIdAndName(userId, name).isPresent()) continue;
				byte[] data = Base64.getDecoder().decode(b64);
				assets.add(MediaAssetEntity.builder()
						.id("ast-" + shortId())
						.ownerUserId(userId)
						.name(name)
						.mimeType(n.path("mimeType").asString("image/png"))
						.data(data)
						.sizeBytes(data.length)
						.build());
			}
		}
		assetRepository.saveAll(assets);

		Map<String, Integer> stats = new LinkedHashMap<>();
		stats.put("packages", packages.size());
		stats.put("attempts", attempts.size());
		stats.put("preferences", prefs.size());
		stats.put("assets", assets.size());
		return stats;
	}

	private static String nonBlank(String s, String fallback) {
		return (s != null && !s.isBlank()) ? s.trim() : fallback;
	}

	private static String shortId() {
		return UUID.randomUUID().toString().replace("-", "").substring(0, 10);
	}

	private static Instant parseInstant(JsonNode node, Instant fallback) {
		if (node == null || node.isNull() || node.asString("").isBlank()) return fallback;
		try {
			return Instant.parse(node.asString().trim());
		} catch (Exception ignored) {
			return fallback;
		}
	}
}
