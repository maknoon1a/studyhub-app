package com.studyhub.dto;

import java.time.Instant;
import java.util.List;
import tools.jackson.databind.JsonNode;

public record AttemptDto(
		String id,
		String packageId,
		String course,
		String section,
		String status,
		String sourceAttemptId,
		List<String> questionOrder,
		JsonNode optionOrders,
		JsonNode config,
		Instant startedAt,
		Instant endsAt,
		Instant pausedAt,
		long totalPausedMs,
		Instant submittedAt,
		int elapsedSeconds,
		int currentIndex,
		JsonNode answers,
		List<String> flags,
		JsonNode scratchpad,
		JsonNode selfGrades,
		Double scoreEarned,
		Double scoreMax,
		JsonNode scoreBreakdown,
		int revision,
		Instant updatedAt
) {}
