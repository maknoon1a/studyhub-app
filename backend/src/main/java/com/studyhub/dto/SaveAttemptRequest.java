package com.studyhub.dto;

import java.time.Instant;
import java.util.List;
import tools.jackson.databind.JsonNode;

public record SaveAttemptRequest(
		int expectedRevision,
		boolean forceOverwrite,
		Integer currentIndex,
		JsonNode answers,
		List<String> flags,
		JsonNode scratchpad,
		Instant endsAt,
		Instant pausedAt,
		Long totalPausedMs,
		Integer elapsedSeconds
) {}
