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
			boolean inBuiltin,
			int sortOrder,
			Instant createdAt,
			Instant updatedAt
	) {}

	public record CreateCourseRequest(
			String code,
			String name,
			List<CourseSectionDto> sections,
			Boolean syncToBuiltin
	) {}

	public record UpdateCourseRequest(
			String code,
			String name,
			List<CourseSectionDto> sections,
			Boolean active,
			Boolean syncToBuiltin
	) {}

	public record ToggleCourseActiveRequest(boolean active) {}

	public record BuiltinCourseCatalogDto(
			String code,
			String slug,
			String name,
			List<CourseSectionDto> sections,
			int packageCount,
			int questionCount,
			boolean installed,
			boolean active
	) {}

	public record InstallBuiltinsRequest(List<String> codes) {}

	public record InstallBuiltinsResult(
			int coursesAdded,
			int coursesActivated,
			int packagesAdded,
			List<CourseDto> courses
	) {}
}
