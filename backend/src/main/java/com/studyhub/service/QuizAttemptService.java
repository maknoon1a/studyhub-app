package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.common.ConflictException;
import com.studyhub.common.JsonCodec;
import com.studyhub.common.ResourceNotFoundException;
import com.studyhub.dto.AttemptDto;
import com.studyhub.dto.CreateAttemptRequest;
import com.studyhub.dto.SaveAttemptRequest;
import com.studyhub.dto.SelfGradeRequest;
import com.studyhub.dto.SubmitAttemptRequest;
import com.studyhub.model.PracticePackageEntity;
import com.studyhub.model.QuizAttemptEntity;
import com.studyhub.repository.PracticePackageRepository;
import com.studyhub.repository.QuizAttemptRepository;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class QuizAttemptService {

	private final QuizAttemptRepository attemptRepository;
	private final PracticePackageRepository packageRepository;
	private final JsonCodec jsonCodec;

	@Transactional
	public AttemptDto create(CreateAttemptRequest req) {
		String userId = AuthContext.requireUserId();
		PracticePackageEntity pkg = packageRepository.findByIdAndOwnerUserId(req.packageId(), userId)
				.orElseThrow(() -> new ResourceNotFoundException("Practice package not found: " + req.packageId()));

		Instant now = Instant.now();
		Instant endsAt = (req.timerMinutes() != null && req.timerMinutes() > 0)
				? now.plusSeconds(req.timerMinutes() * 60L)
				: null;

		QuizAttemptEntity entity = QuizAttemptEntity.builder()
				.id("att-" + UUID.randomUUID().toString().substring(0, 12))
				.ownerUserId(userId)
				.packageId(pkg.getId())
				.course(pkg.getCourse())
				.section(pkg.getSection())
				.status("IN_PROGRESS")
				.sourceAttemptId(req.sourceAttemptId())
				.questionOrderJson(jsonCodec.write(req.questionOrder() != null ? req.questionOrder() : List.of()))
				.optionOrdersJson(req.optionOrders() != null ? jsonCodec.write(req.optionOrders()) : "{}")
				.configJson(req.config() != null ? jsonCodec.write(req.config()) : "{}")
				.startedAt(now)
				.endsAt(endsAt)
				.totalPausedMs(0L)
				.elapsedSeconds(0)
				.currentIndex(0)
				.answersJson("{}")
				.flagsJson("[]")
				.scratchpadJson("{}")
				.selfGradesJson("{}")
				.revision(1)
				.build();

		return toDto(attemptRepository.save(entity));
	}

	@Transactional(readOnly = true)
	public AttemptDto getById(String id) {
		return toDto(findOrThrow(id));
	}

	@Transactional(readOnly = true)
	public List<AttemptDto> listAll() {
		String userId = AuthContext.requireUserId();
		return attemptRepository.findByOwnerUserIdOrderByUpdatedAtDesc(userId).stream().map(this::toDto).toList();
	}

	@Transactional(readOnly = true)
	public List<AttemptDto> listByPackage(String packageId) {
		String userId = AuthContext.requireUserId();
		return attemptRepository.findByOwnerUserIdAndPackageIdOrderByStartedAtDesc(userId, packageId)
				.stream()
				.map(this::toDto)
				.toList();
	}

	@Transactional
	public AttemptDto autosave(String id, SaveAttemptRequest req) {
		QuizAttemptEntity entity = findOrThrow(id);
		if (!"IN_PROGRESS".equals(entity.getStatus())) {
			throw new ConflictException("This attempt has already been submitted and can no longer be edited.");
		}
		if (!req.forceOverwrite() && req.expectedRevision() != entity.getRevision()) {
			throw new ConflictException(
					"This attempt was updated in another tab. Reload or take over the session.",
					Map.of("currentRevision", entity.getRevision())
			);
		}
		if (req.currentIndex() != null) entity.setCurrentIndex(Math.max(0, req.currentIndex()));
		if (req.answers() != null) entity.setAnswersJson(jsonCodec.write(req.answers()));
		if (req.flags() != null) entity.setFlagsJson(jsonCodec.write(req.flags()));
		if (req.scratchpad() != null) entity.setScratchpadJson(jsonCodec.write(req.scratchpad()));
		if (req.endsAt() != null) entity.setEndsAt(req.endsAt());
		entity.setPausedAt(req.pausedAt());
		if (req.totalPausedMs() != null) entity.setTotalPausedMs(Math.max(0L, req.totalPausedMs()));
		if (req.elapsedSeconds() != null) entity.setElapsedSeconds(Math.max(0, req.elapsedSeconds()));
		entity.setRevision(entity.getRevision() + 1);
		return toDto(attemptRepository.save(entity));
	}

	@Transactional
	public AttemptDto submit(String id, SubmitAttemptRequest req) {
		QuizAttemptEntity entity = findOrThrow(id);
		if (req.answers() != null) entity.setAnswersJson(jsonCodec.write(req.answers()));
		if (req.flags() != null) entity.setFlagsJson(jsonCodec.write(req.flags()));
		if (req.scratchpad() != null) entity.setScratchpadJson(jsonCodec.write(req.scratchpad()));
		entity.setElapsedSeconds(Math.max(0, req.elapsedSeconds()));
		entity.setScoreEarned(req.scoreEarned());
		entity.setScoreMax(req.scoreMax());
		entity.setScoreBreakdownJson(jsonCodec.write(req.scoreBreakdown()));
		entity.setStatus("SUBMITTED");
		entity.setPausedAt(null);
		if (entity.getSubmittedAt() == null) {
			entity.setSubmittedAt(Instant.now());
		}
		entity.setRevision(entity.getRevision() + 1);
		return toDto(attemptRepository.save(entity));
	}

	@Transactional
	public AttemptDto updateSelfGrade(String id, SelfGradeRequest req) {
		QuizAttemptEntity entity = findOrThrow(id);
		if (req.selfGrades() != null) entity.setSelfGradesJson(jsonCodec.write(req.selfGrades()));
		entity.setScoreEarned(req.scoreEarned());
		entity.setScoreMax(req.scoreMax());
		entity.setScoreBreakdownJson(jsonCodec.write(req.scoreBreakdown()));
		entity.setRevision(entity.getRevision() + 1);
		return toDto(attemptRepository.save(entity));
	}

	@Transactional
	public void delete(String id) {
		QuizAttemptEntity entity = findOrThrow(id);
		attemptRepository.delete(entity);
	}

	private QuizAttemptEntity findOrThrow(String id) {
		String userId = AuthContext.requireUserId();
		return attemptRepository.findByIdAndOwnerUserId(id, userId)
				.orElseThrow(() -> new ResourceNotFoundException("Attempt not found: " + id));
	}

	private AttemptDto toDto(QuizAttemptEntity e) {
		return new AttemptDto(
				e.getId(),
				e.getPackageId(),
				e.getCourse(),
				e.getSection(),
				e.getStatus(),
				e.getSourceAttemptId(),
				jsonCodec.readStringList(e.getQuestionOrderJson()),
				jsonCodec.readTree(e.getOptionOrdersJson()),
				jsonCodec.readTree(e.getConfigJson()),
				e.getStartedAt(),
				e.getEndsAt(),
				e.getPausedAt(),
				e.getTotalPausedMs(),
				e.getSubmittedAt(),
				e.getElapsedSeconds(),
				e.getCurrentIndex(),
				jsonCodec.readTree(e.getAnswersJson()),
				jsonCodec.readStringList(e.getFlagsJson()),
				jsonCodec.readTree(e.getScratchpadJson()),
				jsonCodec.readTree(e.getSelfGradesJson()),
				e.getScoreEarned(),
				e.getScoreMax(),
				e.getScoreBreakdownJson() != null ? jsonCodec.readTree(e.getScoreBreakdownJson()) : null,
				e.getRevision(),
				e.getUpdatedAt()
		);
	}
}
