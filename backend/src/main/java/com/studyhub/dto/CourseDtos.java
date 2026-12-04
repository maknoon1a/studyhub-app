package com.studyhub.dto;

import java.time.Instant;
import java.util.List;

public final class CourseDtos {
	private CourseDtos() {}

	public record CourseSectionDto(String id, String label) {}

	public record CourseDto(
			String id,
			String code,
			String slug,
			String name,
			List<CourseSectionDto> sections,
			boolean active,
			int sortOrder,
			Instant createdAt,
			Instant updatedAt
	) {}

	public record CreateCourseRequest(
			String code,
			String name,
			List<CourseSectionDto> sections
	) {}

	public record UpdateCourseRequest(
			String code,
			String name,
			List<CourseSectionDto> sections,
			Boolean active
	) {}

	public record ToggleCourseActiveRequest(boolean active) {}
}
