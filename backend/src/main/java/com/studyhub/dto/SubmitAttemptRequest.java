package com.studyhub.dto;

import java.util.List;
import tools.jackson.databind.JsonNode;

public record SubmitAttemptRequest(
		JsonNode answers,
		List<String> flags,
		JsonNode scratchpad,
		int elapsedSeconds,
		double scoreEarned,
		double scoreMax,
		JsonNode scoreBreakdown
) {}
