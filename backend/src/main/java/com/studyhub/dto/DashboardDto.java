package com.studyhub.dto;

import java.time.Instant;
import java.util.List;

public record DashboardDto(
		Summary summary,
		ContinueItem continueItem,
		List<RecentAttemptItem> recentAttempts,
		List<RecentScoreItem> recentScores,
		List<WeakTopicItem> weakTopics,
		List<ExamDateItem> examDates
) {

	public record Summary(
			int totalPackages,
			int totalQuestions,
			int completedAttempts,
			int inProgressAttempts,
			Double averageScorePercent
	) {}

	public record ContinueItem(
			String attemptId,
			String packageId,
			String course,
			String section,
			String packageTitle,
			int answeredCount,
			int totalQuestions,
			int currentIndex,
			Instant startedAt,
			Instant updatedAt,
			Instant endsAt
	) {}

	public record RecentAttemptItem(
			String attemptId,
			String packageId,
			String course,
			String section,
			String packageTitle,
			double scoreEarned,
			double scoreMax,
			double scorePercent,
			int elapsedSeconds,
			Instant submittedAt,
			int pendingSelfGradeCount,
			boolean retryWrong
	) {}

	public record RecentScoreItem(
			String packageId,
			String course,
			String section,
			String packageTitle,
			int attemptCount,
			double lastScorePercent,
			double bestScorePercent,
			String lastAttemptId,
			Instant lastSubmittedAt
	) {}

	public record WeakTopicItem(
			String course,
			String topic,
			double earned,
			double max,
			double accuracyPercent,
			int questionCount,
			String recommendedPackageId,
			String recommendedSection,
			String recommendedPackageTitle
	) {}

	public record ExamDateItem(
			String id,
			String course,
			String examType,
			String label,
			String date,
			String time,
			String note
	) {}
}
