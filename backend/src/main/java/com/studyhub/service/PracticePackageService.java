package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.common.JsonCodec;
import com.studyhub.common.ResourceNotFoundException;
import com.studyhub.dto.PackageDto;
import com.studyhub.dto.PackageSummaryDto;
import com.studyhub.model.PracticePackageEntity;
import com.studyhub.model.QuizAttemptEntity;
import com.studyhub.repository.PracticePackageRepository;
import com.studyhub.repository.QuizAttemptRepository;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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

		return entities.stream()
				.map(entity -> toSummary(entity, attemptsByPackage.getOrDefault(entity.getId(), List.of())))
				.toList();
	}

	@Transactional(readOnly = true)
	public PackageDto getById(String id) {
		String userId = AuthContext.requireUserId();
		PracticePackageEntity entity = packageRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Paket soal tidak ditemukan: " + id));
		return toDto(entity);
	}

	@Transactional
	public List<PackageDto> importPackages(List<PackageDto> incoming) {
		String userId = AuthContext.requireUserId();
		if (incoming == null || incoming.isEmpty()) {
			throw new IllegalArgumentException("Daftar paket tidak boleh kosong.");
		}
		String userPrefix = userId.length() > 12 ? userId.substring(4, 12) : userId;
		List<PackageDto> saved = new ArrayList<>();
		for (PackageDto dto : incoming) {
			String rawId = (dto.id() != null && !dto.id().isBlank())
					? dto.id().trim()
					: "pkg-" + UUID.randomUUID().toString().substring(0, 8);
			String scopedId = rawId.startsWith(userPrefix + "--") ? rawId : userPrefix + "--" + rawId;
			if (scopedId.length() > 128) {
				scopedId = scopedId.substring(0, 128);
			}
			String finalId = scopedId;
			PracticePackageEntity entity = packageRepository.findByIdAndOwnerUserId(finalId, userId)
					.orElseGet(() -> PracticePackageEntity.builder()
							.id(finalId)
							.ownerUserId(userId)
							.seed(false)
							.build());
			applyDto(entity, dto);
			saved.add(toDto(packageRepository.save(entity)));
		}
		return saved;
	}

	@Transactional
	public PackageDto update(String id, PackageDto dto) {
		String userId = AuthContext.requireUserId();
		PracticePackageEntity entity = packageRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Paket soal tidak ditemukan: " + id));
		applyDto(entity, dto);
		return toDto(packageRepository.save(entity));
	}

	@Transactional
	public void delete(String id) {
		String userId = AuthContext.requireUserId();
		PracticePackageEntity entity = packageRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Paket soal tidak ditemukan: " + id));
		attemptRepository.deleteByOwnerUserIdAndPackageId(userId, entity.getId());
		packageRepository.delete(entity);
	}

	private void applyDto(PracticePackageEntity entity, PackageDto dto) {
		if (dto.course() == null || dto.course().isBlank()) {
			throw new IllegalArgumentException("Field 'course' wajib diisi.");
		}
		if (dto.section() == null || dto.section().isBlank()) {
			throw new IllegalArgumentException("Field 'section' wajib diisi.");
		}
		if (dto.title() == null || dto.title().isBlank()) {
			throw new IllegalArgumentException("Field 'title' wajib diisi.");
		}
		if (dto.questions() == null || !dto.questions().isArray() || dto.questions().isEmpty()) {
			throw new IllegalArgumentException("Paket wajib memiliki minimal 1 soal.");
		}
		entity.setCourse(dto.course().trim().toUpperCase());
		entity.setSection(dto.section().trim().toLowerCase());
		entity.setTitle(dto.title().trim());
		entity.setDescription(dto.description() != null ? dto.description() : "");
		entity.setSuggestedMinutes(Math.max(1, dto.suggestedMinutes()));
		entity.setTopicsJson(jsonCodec.write(dto.topics() != null ? dto.topics() : List.of()));
		entity.setDifficulty(dto.difficulty() != null && !dto.difficulty().isBlank() ? dto.difficulty() : "medium");
		entity.setAllowOpenBook(dto.allowOpenBook());
		entity.setCheatSheet(dto.cheatSheet());
		entity.setQuestionsJson(jsonCodec.write(dto.questions()));
	}

	private PackageSummaryDto toSummary(PracticePackageEntity entity, List<QuizAttemptEntity> attempts) {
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
			for (JsonNode q : questions) {
				String type = q.path("type").asString("");
				typeCounts.merge(type, 1, Integer::sum);
				totalPoints += q.path("points").asDouble(0);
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
				entity.getCheatSheet(),
				jsonCodec.readTree(entity.getQuestionsJson()),
				entity.getCreatedAt(),
				entity.getUpdatedAt()
		);
	}
}
