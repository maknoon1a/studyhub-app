package com.studyhub.dto;

import java.time.Instant;
import java.util.List;
import java.util.Map;

public record PackageSummaryDto(
		String id,
		String course,
		String section,
		String title,
		String description,
		int suggestedMinutes,
		List<String> topics,
		String difficulty,
		boolean allowOpenBook,
		boolean builtIn,
		int questionCount,
		Map<String, Integer> typeCounts,
		double totalPoints,
		int attemptCount,
		Double bestScorePercent,
		Double lastScorePercent,
		String inProgressAttemptId,
		Instant createdAt,
		Instant updatedAt
) {}
