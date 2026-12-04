package com.studyhub.dto;

import java.time.Instant;
import java.util.List;
import tools.jackson.databind.JsonNode;

public record PackageDto(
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
		String cheatSheet,
		JsonNode questions,
		Instant createdAt,
		Instant updatedAt
) {}
