package com.studyhub.dto;

import tools.jackson.databind.JsonNode;

public record SelfGradeRequest(
		JsonNode selfGrades,
		double scoreEarned,
		double scoreMax,
		JsonNode scoreBreakdown
) {}
