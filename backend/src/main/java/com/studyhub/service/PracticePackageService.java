package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.auth.OwnerPolicy;
import com.studyhub.common.ForbiddenException;
import com.studyhub.common.JsonCodec;
import com.studyhub.common.ResourceNotFoundException;
import com.studyhub.dto.PackageDto;
import com.studyhub.dto.PackageSummaryDto;
import com.studyhub.model.BuiltinPackageEntity;
import com.studyhub.model.PracticePackageEntity;
import com.studyhub.model.QuizAttemptEntity;
import com.studyhub.repository.BuiltinPackageRepository;
import com.studyhub.repository.PracticePackageRepository;
import com.studyhub.repository.QuizAttemptRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class PracticePackageService {

	private final PracticePackageRepository packageRepository;
	private final QuizAttemptRepository attemptRepository;
	private final BuiltinPackageRepository builtinPackageRepository;
	private final OwnerPolicy ownerPolicy;
	private final JsonCodec jsonCodec;

	@Transactional(readOnly = true)
	public List<PackageSummaryDto> listSummaries(String course, String section) {
		String userId = AuthContext.requireUserId();
		List<PracticePackageEntity> entities;
		if (course != null && !course.isBlank() && section != null && !section.isBlank()) {
			entities = packageRepository.findByOwnerUserIdAndCourseIgnoreCaseAndSectionIgnoreCaseOrderByCreatedAtAsc(
					userId, course, section);
		} else if (course != null && !course.isBlank()) {
			entities = packageRepository.findByOwnerUserIdAndCourseIgnoreCaseOrderByCreatedAtAsc(userId, course);
		} else {
			entities = packageRepository.findByOwnerUserIdOrderByCourseAscSectionAscCreatedAtAsc(userId);
		}

		Map<String, List<QuizAttemptEntity>> attemptsByPackage = attemptRepository
				.findByOwnerUserIdOrderByUpdatedAtDesc(userId)
				.stream()
				.collect(Collectors.groupingBy(QuizAttemptEntity::getPackageId));

		Set<String> builtinIds = builtinPackageRepository.findAll()
				.stream()
				.map(BuiltinPackageEntity::getId)
				.collect(Collectors.toSet());
		String userPrefix = userPrefixOf(userId);

		return entities.stream()
				.map(entity -> {
					boolean builtIn = entity.isSeed()
							|| builtinIds.contains(stripPrefix(entity.getId(), userPrefix));
					return toSummary(entity, attemptsByPackage.getOrDefault(entity.getId(), List.of()), builtIn);
				})
				.toList();
	}

	@Transactional(readOnly = true)
	public PackageDto getById(String id) {
		String userId = AuthContext.requireUserId();
		PracticePackageEntity entity = packageRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Practice package not found: " + id));
		return toDto(entity);
	}

	@Transactional
	public List<PackageDto> importPackages(List<PackageDto> incoming, boolean syncToBuiltin) {
		String userId = AuthContext.requireUserId();
		if (incoming == null || incoming.isEmpty()) {
			throw new IllegalArgumentException("Package list cannot be empty.");
		}
		boolean isOwner = ownerPolicy.isCurrentUserOwner();
		boolean applyBuiltin = syncToBuiltin && isOwner;
		String userPrefix = userPrefixOf(userId);
		List<PackageDto> saved = new ArrayList<>();
		for (PackageDto dto : incoming) {
			String rawId = (dto.id() != null && !dto.id().isBlank())
					? dto.id().trim()
					: "pkg-" + UUID.randomUUID().toString().substring(0, 8);
			String canonicalId = stripPrefix(rawId, userPrefix);
			String scopedId = rawId.startsWith(userPrefix + "--") ? rawId : userPrefix + "--" + rawId;
			if (scopedId.length() > 128) {
				scopedId = scopedId.substring(0, 128);
			}
			String finalId = scopedId;
			PracticePackageEntity existing = packageRepository.findByIdAndOwnerUserId(finalId, userId).orElse(null);
			if (existing != null && isBuiltInPackage(existing) && !isOwner) {
				throw new ForbiddenException(
						"Built-in practice packages cannot be overwritten. Use a different package ID to save a custom copy.");
			}
			PracticePackageEntity entity = existing != null
					? existing
					: PracticePackageEntity.builder()
							.id(finalId)
							.ownerUserId(userId)
							.seed(applyBuiltin)
							.build();
			applyDto(entity, dto);
			PracticePackageEntity savedEntity = packageRepository.save(entity);
			if (applyBuiltin) {
				upsertBuiltinPackage(canonicalId, savedEntity);
			}
			saved.add(toDto(savedEntity));
		}
		return saved;
	}

	@Transactional
	public PackageDto update(String id, PackageDto dto, boolean syncToBuiltin) {
		String userId = AuthContext.requireUserId();
		PracticePackageEntity entity = packageRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Practice package not found: " + id));
		if (isBuiltInPackage(entity) && !ownerPolicy.isCurrentUserOwner()) {
			throw new ForbiddenException("Built-in practice packages are read-only and can only be edited by the owner.");
		}
		applyDto(entity, dto);
		PracticePackageEntity saved = packageRepository.save(entity);
		if (syncToBuiltin && ownerPolicy.isCurrentUserOwner()) {
			upsertBuiltinPackage(stripPrefix(saved.getId(), userPrefixOf(userId)), saved);
		}
		return toDto(saved);
	}

	@Transactional
	public void delete(String id, boolean syncToBuiltin) {
		String userId = AuthContext.requireUserId();
		PracticePackageEntity entity = packageRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Practice package not found: " + id));
		if (syncToBuiltin && ownerPolicy.isCurrentUserOwner()) {
			String canonicalId = stripPrefix(entity.getId(), userPrefixOf(userId));
			builtinPackageRepository.deleteById(canonicalId);
		}
		attemptRepository.deleteByOwnerUserIdAndPackageId(userId, entity.getId());
		packageRepository.delete(entity);
	}

	private boolean isBuiltInPackage(PracticePackageEntity entity) {
		if (entity.isSeed()) return true;
		String canonicalId = stripPrefix(entity.getId(), userPrefixOf(entity.getOwnerUserId()));
		return builtinPackageRepository.existsById(canonicalId);
	}

	private static String userPrefixOf(String userId) {
		return userId.length() > 12 ? userId.substring(4, 12) : userId;
	}

	private void upsertBuiltinPackage(String canonicalId, PracticePackageEntity src) {
		String cleanId = canonicalId.length() > 128 ? canonicalId.substring(0, 128) : canonicalId;
		BuiltinPackageEntity bp = builtinPackageRepository.findById(cleanId)
				.orElseGet(() -> BuiltinPackageEntity.builder().id(cleanId).build());
		bp.setCourse(src.getCourse().toUpperCase(Locale.ROOT));
		bp.setSection(src.getSection().toLowerCase(Locale.ROOT));
		bp.setTitle(src.getTitle());
		bp.setDescription(src.getDescription());
		bp.setSuggestedMinutes(src.getSuggestedMinutes());
		bp.setTopicsJson(src.getTopicsJson());
		bp.setDifficulty(src.getDifficulty());
		bp.setAllowOpenBook(src.isAllowOpenBook());
		bp.setCheatSheet(src.getCheatSheet());
		bp.setQuestionsJson(src.getQuestionsJson());
		builtinPackageRepository.save(bp);
	}

	private static String stripPrefix(String id, String userPrefix) {
		String prefix = userPrefix + "--";
		return id.startsWith(prefix) ? id.substring(prefix.length()) : id;
	}

	private void applyDto(PracticePackageEntity entity, PackageDto dto) {
		if (dto.course() == null || dto.course().isBlank()) {
			throw new IllegalArgumentException("Field 'course' is required.");
		}
		if (dto.section() == null || dto.section().isBlank()) {
			throw new IllegalArgumentException("Field 'section' is required.");
		}
		if (dto.title() == null || dto.title().isBlank()) {
			throw new IllegalArgumentException("Field 'title' is required.");
		}
		if (dto.questions() == null || !dto.questions().isArray() || dto.questions().isEmpty()) {
			throw new IllegalArgumentException("Package must contain at least 1 question.");
		}
		entity.setCourse(dto.course().trim().toUpperCase(Locale.ROOT));
		entity.setSection(dto.section().trim().toLowerCase(Locale.ROOT));
		entity.setTitle(dto.title().trim());
		entity.setDescription(dto.description() != null ? dto.description() : "");
		entity.setSuggestedMinutes(dto.suggestedMinutes() != null ? Math.max(1, dto.suggestedMinutes()) : 45);
		entity.setTopicsJson(jsonCodec.write(dto.topics() != null ? dto.topics() : List.of()));
		entity.setDifficulty(dto.difficulty() != null && !dto.difficulty().isBlank() ? dto.difficulty() : "medium");
		entity.setAllowOpenBook(Boolean.TRUE.equals(dto.allowOpenBook()));
		entity.setCheatSheet(dto.cheatSheet());
		entity.setQuestionsJson(jsonCodec.write(dto.questions()));
	}

	private PackageSummaryDto toSummary(PracticePackageEntity entity, List<QuizAttemptEntity> attempts, boolean builtIn) {
		JsonNode questions = jsonCodec.readTree(entity.getQuestionsJson());
		int questionCount = 0;
		double totalPoints = 0;
		Map<String, Integer> typeCounts = new LinkedHashMap<>();
		typeCounts.put("fill_in_group", 0);
		typeCounts.put("multiple_choice", 0);
		typeCounts.put("true_false", 0);
		typeCounts.put("essay", 0);

		if (questions.isArray()) {
			questionCount = questions.size();
			double scoredPoints = 0;
			int nonEssayCount = 0;
			for (JsonNode q : questions) {
				String type = q.path("type").asString("");
				typeCounts.merge(type, 1, Integer::sum);
				double pts = q.path("points").asDouble(0);
				totalPoints += pts;
				if (!"essay".equals(type)) {
					scoredPoints += pts;
					nonEssayCount++;
				} else if (q.path("scored").asBoolean(false)) {
					scoredPoints += pts;
				}
			}
			// Optional essays do not count toward total package score when auto-graded questions exist,
			// while explicitly scored essays (e.g. official UAS essays) always count.
			if (nonEssayCount > 0) {
				totalPoints = scoredPoints;
			}
		}

		String inProgressAttemptId = null;
		Double bestPercent = null;
		Double lastPercent = null;
		int submittedCount = 0;

		for (QuizAttemptEntity attempt : attempts) {
			if ("IN_PROGRESS".equals(attempt.getStatus())) {
				if (inProgressAttemptId == null) {
					inProgressAttemptId = attempt.getId();
				}
			} else if ("SUBMITTED".equals(attempt.getStatus())) {
				submittedCount++;
				if (attempt.getScoreEarned() != null && attempt.getScoreMax() != null && attempt.getScoreMax() > 0) {
					double pct = (attempt.getScoreEarned() / attempt.getScoreMax()) * 100.0;
					if (lastPercent == null) {
						lastPercent = Math.round(pct * 10.0) / 10.0;
					}
					if (bestPercent == null || pct > bestPercent) {
						bestPercent = Math.round(pct * 10.0) / 10.0;
					}
				}
			}
		}

		return new PackageSummaryDto(
				entity.getId(),
				entity.getCourse(),
				entity.getSection(),
				entity.getTitle(),
				entity.getDescription(),
				entity.getSuggestedMinutes(),
				jsonCodec.readStringList(entity.getTopicsJson()),
				entity.getDifficulty(),
				entity.isAllowOpenBook(),
				builtIn,
				questionCount,
				typeCounts,
				Math.round(totalPoints * 100.0) / 100.0,
				submittedCount,
				bestPercent,
				lastPercent,
				inProgressAttemptId,
				entity.getCreatedAt(),
				entity.getUpdatedAt()
		);
	}

	private PackageDto toDto(PracticePackageEntity entity) {
		return new PackageDto(
				entity.getId(),
				entity.getCourse(),
				entity.getSection(),
				entity.getTitle(),
				entity.getDescription(),
				entity.getSuggestedMinutes(),
				jsonCodec.readStringList(entity.getTopicsJson()),
				entity.getDifficulty(),
				entity.isAllowOpenBook(),
				isBuiltInPackage(entity),
				entity.getCheatSheet(),
				jsonCodec.readTree(entity.getQuestionsJson()),
				entity.getCreatedAt(),
				entity.getUpdatedAt()
		);
	}
}
