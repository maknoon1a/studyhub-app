package com.studyhub.dto;

import java.util.List;
import tools.jackson.databind.JsonNode;

public record CreateAttemptRequest(
		String packageId,
		String sourceAttemptId,
		List<String> questionOrder,
		JsonNode optionOrders,
		JsonNode config,
		Integer timerMinutes
) {}
