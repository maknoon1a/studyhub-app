package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.common.JsonCodec;
import com.studyhub.dto.DashboardDto;
import com.studyhub.dto.DashboardDto.ContinueItem;
import com.studyhub.dto.DashboardDto.ExamDateItem;
import com.studyhub.dto.DashboardDto.RecentAttemptItem;
import com.studyhub.dto.DashboardDto.RecentScoreItem;
import com.studyhub.dto.DashboardDto.Summary;
import com.studyhub.dto.DashboardDto.WeakTopicItem;
import com.studyhub.model.PracticePackageEntity;
import com.studyhub.model.QuizAttemptEntity;
import com.studyhub.repository.PracticePackageRepository;
import com.studyhub.repository.QuizAttemptRepository;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Service
@RequiredArgsConstructor
public class DashboardService {

	private final PracticePackageRepository packageRepository;
	private final QuizAttemptRepository attemptRepository;
	private final PreferenceService preferenceService;
	private final JsonCodec jsonCodec;

	@Transactional(readOnly = true)
	public DashboardDto getDashboard() {
		String userId = AuthContext.requireUserId();
		List<PracticePackageEntity> packages = packageRepository
				.findByOwnerUserIdOrderByCourseAscSectionAscCreatedAtAsc(userId);
		List<QuizAttemptEntity> allAttempts = attemptRepository.findByOwnerUserIdOrderByUpdatedAtDesc(userId);

		Map<String, PracticePackageEntity> packageMap = new HashMap<>();
		int totalQuestions = 0;
		for (PracticePackageEntity pkg : packages) {
			packageMap.put(pkg.getId(), pkg);
			JsonNode qNode = jsonCodec.readTree(pkg.getQuestionsJson());
			if (qNode.isArray()) {
				totalQuestions += qNode.size();
			}
		}

		List<QuizAttemptEntity> inProgress = new ArrayList<>();
		List<QuizAttemptEntity> submitted = new ArrayList<>();
		for (QuizAttemptEntity a : allAttempts) {
			if ("IN_PROGRESS".equals(a.getStatus())) {
				inProgress.add(a);
			} else if ("SUBMITTED".equals(a.getStatus())) {
				submitted.add(a);
			}
		}

		// Sort submitted by submittedAt desc (fallback updatedAt)
		submitted.sort(Comparator.comparing(
				(QuizAttemptEntity a) -> a.getSubmittedAt() != null ? a.getSubmittedAt() : a.getUpdatedAt(),
				Comparator.nullsLast(Comparator.reverseOrder())
		));

		// Summary & average score
		double pctSum = 0;
		int pctCount = 0;
		for (QuizAttemptEntity a : submitted) {
			if (a.getScoreEarned() != null && a.getScoreMax() != null && a.getScoreMax() > 0) {
				pctSum += (a.getScoreEarned() / a.getScoreMax()) * 100.0;
				pctCount++;
			}
		}
		Double avgPct = pctCount > 0 ? round1(pctSum / pctCount) : null;
		Summary summary = new Summary(
				packages.size(),
				totalQuestions,
				submitted.size(),
				inProgress.size(),
				avgPct
		);

		// Continue item (most recently updated IN_PROGRESS attempt)
		ContinueItem continueItem = null;
		for (QuizAttemptEntity a : inProgress) {
			PracticePackageEntity pkg = packageMap.get(a.getPackageId());
			if (pkg == null) continue;
			List<String> order = jsonCodec.readStringList(a.getQuestionOrderJson());
			int answeredCount = countAnswered(jsonCodec.readTree(a.getAnswersJson()));
			continueItem = new ContinueItem(
					a.getId(),
					pkg.getId(),
					pkg.getCourse(),
					pkg.getSection(),
					pkg.getTitle(),
					answeredCount,
					order.size(),
					a.getCurrentIndex(),
					a.getStartedAt(),
					a.getUpdatedAt(),
					a.getEndsAt()
			);
			break;
		}

		// Recent submitted attempts (latest 6)
		List<RecentAttemptItem> recentAttempts = new ArrayList<>();
		for (QuizAttemptEntity a : submitted) {
			if (recentAttempts.size() >= 6) break;
			PracticePackageEntity pkg = packageMap.get(a.getPackageId());
			if (pkg == null) continue;
			double earned = a.getScoreEarned() != null ? a.getScoreEarned() : 0.0;
			double max = a.getScoreMax() != null ? a.getScoreMax() : 0.0;
			double pct = max > 0 ? round1((earned / max) * 100.0) : 0.0;
			int pendingCount = countPendingSelfGrades(a.getScoreBreakdownJson());
			recentAttempts.add(new RecentAttemptItem(
					a.getId(),
					pkg.getId(),
					pkg.getCourse(),
					pkg.getSection(),
					pkg.getTitle(),
					round2(earned),
					round2(max),
					pct,
					a.getElapsedSeconds(),
					a.getSubmittedAt() != null ? a.getSubmittedAt() : a.getUpdatedAt(),
					pendingCount,
					a.getSourceAttemptId() != null && !a.getSourceAttemptId().isBlank()
			));
		}

		// Recent scores per package (ordered by latest submission)
		Map<String, PackageScoreAgg> pkgAggMap = new LinkedHashMap<>();
		for (QuizAttemptEntity a : submitted) {
			PracticePackageEntity pkg = packageMap.get(a.getPackageId());
			if (pkg == null || a.getScoreEarned() == null || a.getScoreMax() == null || a.getScoreMax() <= 0) {
				continue;
			}
			double pct = round1((a.getScoreEarned() / a.getScoreMax()) * 100.0);
			Instant subAt = a.getSubmittedAt() != null ? a.getSubmittedAt() : a.getUpdatedAt();
			PackageScoreAgg agg = pkgAggMap.computeIfAbsent(pkg.getId(), k -> new PackageScoreAgg(pkg, pct, a.getId(), subAt));
			agg.count++;
			if (pct > agg.bestPct) {
				agg.bestPct = pct;
			}
		}
		List<RecentScoreItem> recentScores = pkgAggMap.values().stream()
				.map(agg -> new RecentScoreItem(
						agg.pkg.getId(),
						agg.pkg.getCourse(),
						agg.pkg.getSection(),
						agg.pkg.getTitle(),
						agg.count,
						agg.lastPct,
						agg.bestPct,
						agg.lastAttemptId,
						agg.lastSubmittedAt
				))
				.toList();

		// Weak topics aggregation across all submitted attempts
		Map<String, TopicAgg> topicAggMap = new HashMap<>();
		for (QuizAttemptEntity a : submitted) {
			if (a.getScoreBreakdownJson() == null || a.getScoreBreakdownJson().isBlank()) continue;
			JsonNode breakdown = jsonCodec.readTree(a.getScoreBreakdownJson());
			JsonNode perQuestion = breakdown.path("perQuestion");
			if (!perQuestion.isArray()) continue;
			for (JsonNode qScore : perQuestion) {
				String topic = qScore.path("topic").asString("").trim();
				if (topic.isEmpty()) continue;
				double earned = qScore.path("earned").asDouble(0.0);
				double max = qScore.path("max").asDouble(0.0);
				if (max <= 0) continue;
				String key = a.getCourse().toUpperCase() + "::" + topic.toLowerCase();
				TopicAgg agg = topicAggMap.computeIfAbsent(key, k -> new TopicAgg(a.getCourse().toUpperCase(), topic));
				agg.earned += earned;
				agg.max += max;
				agg.questionCount++;
			}
		}

		List<WeakTopicItem> weakTopics = topicAggMap.values().stream()
				.map(agg -> {
					double acc = agg.max > 0 ? round1((agg.earned / agg.max) * 100.0) : 0.0;
					PracticePackageEntity rec = findRecommendedPackage(packages, agg.course, agg.topic);
					return new WeakTopicItem(
							agg.course,
							agg.topic,
							round2(agg.earned),
							round2(agg.max),
							acc,
							agg.questionCount,
							rec != null ? rec.getId() : null,
							rec != null ? rec.getSection() : null,
							rec != null ? rec.getTitle() : null
					);
				})
				.sorted(Comparator.comparingDouble(WeakTopicItem::accuracyPercent)
						.thenComparing(Comparator.comparingInt(WeakTopicItem::questionCount).reversed()))
				.limit(8)
				.toList();

		// Exam countdown dates from preferences ('exam_dates')
		List<ExamDateItem> examDates = readExamDates();

		return new DashboardDto(summary, continueItem, recentAttempts, recentScores, weakTopics, examDates);
	}

	private int countAnswered(JsonNode answers) {
		if (answers == null || !answers.isObject()) return 0;
		int count = 0;
		for (Map.Entry<String, JsonNode> entry : answers.properties()) {
			JsonNode val = entry.getValue();
			if (val == null || !val.isObject()) continue;
			if (val.has("optionIds") && val.get("optionIds").isArray() && !val.get("optionIds").isEmpty()) {
				count++;
			} else if (val.has("value") && !val.get("value").isNull()) {
				count++;
			} else if (val.has("text") && !val.get("text").asString("").trim().isEmpty()) {
				count++;
			} else if (val.has("blanks") && val.get("blanks").isObject()) {
				boolean anyFilled = false;
				for (Map.Entry<String, JsonNode> b : val.get("blanks").properties()) {
					JsonNode bv = b.getValue();
					if (bv.isArray() && !bv.isEmpty()) {
						anyFilled = true;
						break;
					}
					if (!bv.isArray() && !bv.asString("").trim().isEmpty()) {
						anyFilled = true;
						break;
					}
				}
				if (anyFilled) count++;
			}
		}
		return count;
	}

	private int countPendingSelfGrades(String breakdownJson) {
		if (breakdownJson == null || breakdownJson.isBlank()) return 0;
		JsonNode node = jsonCodec.readTree(breakdownJson);
		JsonNode perQ = node.path("perQuestion");
		if (!perQ.isArray()) return 0;
		int count = 0;
		for (JsonNode q : perQ) {
			if ("pending".equals(q.path("status").asString(""))) {
				count++;
			}
		}
		return count;
	}

	private PracticePackageEntity findRecommendedPackage(
			List<PracticePackageEntity> packages,
			String course,
			String topic
	) {
		PracticePackageEntity fallback = null;
		for (PracticePackageEntity pkg : packages) {
			if (!pkg.getCourse().equalsIgnoreCase(course)) continue;
			if (fallback == null) fallback = pkg;
			List<String> topics = jsonCodec.readStringList(pkg.getTopicsJson());
			for (String t : topics) {
				if (t.equalsIgnoreCase(topic)) return pkg;
			}
		}
		return fallback;
	}

	private List<ExamDateItem> readExamDates() {
		JsonNode node = preferenceService.get("exam_dates");
		if (node == null || !node.isArray()) return List.of();
		List<ExamDateItem> list = new ArrayList<>();
		for (JsonNode item : node) {
			String date = item.path("date").asString("").trim();
			if (date.isEmpty()) continue;
			String examType = item.path("examType").asString("").trim();
			if (examType.isEmpty()) {
				String legacySection = item.path("section").asString("").trim().toLowerCase();
				if (legacySection.contains("uas")) examType = "UAS";
				else if (legacySection.contains("uts")) examType = "UTS";
				else if (legacySection.contains("kuis") || legacySection.contains("quiz")) examType = "Kuis";
				else examType = "Ujian";
			}
			String time = item.path("time").asString("").trim();
			String note = item.path("note").asString("").trim();
			list.add(new ExamDateItem(
					item.path("id").asString(""),
					item.path("course").asString("").toUpperCase(),
					examType,
					item.path("label").asString(""),
					date,
					time,
					note
			));
		}
		list.sort(Comparator.comparing(ExamDateItem::date)
				.thenComparing(e -> e.time() == null ? "" : e.time()));
		return list;
	}

	private static double round1(double v) {
		return Math.round(v * 10.0) / 10.0;
	}

	private static double round2(double v) {
		return Math.round(v * 100.0) / 100.0;
	}

	private static final class PackageScoreAgg {
		final PracticePackageEntity pkg;
		final double lastPct;
		final String lastAttemptId;
		final Instant lastSubmittedAt;
		double bestPct;
		int count;

		PackageScoreAgg(PracticePackageEntity pkg, double lastPct, String lastAttemptId, Instant lastSubmittedAt) {
			this.pkg = pkg;
			this.lastPct = lastPct;
			this.bestPct = lastPct;
			this.lastAttemptId = lastAttemptId;
			this.lastSubmittedAt = lastSubmittedAt;
		}
	}

	private static final class TopicAgg {
		final String course;
		final String topic;
		double earned;
		double max;
		int questionCount;

		TopicAgg(String course, String topic) {
			this.course = course;
			this.topic = topic;
		}
	}
}
