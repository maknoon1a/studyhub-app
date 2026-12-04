package com.studyhub.dto;

import java.time.Instant;
import java.util.List;

public final class AdminUserDtos {
	private AdminUserDtos() {}

	public record AdminUsersOverviewDto(
			long totalUsers,
			long onlineUsers,
			long activeUsers,
			long inactiveUsers,
			List<AdminUserCardDto> users
	) {}

	public record AdminUserCardDto(
			String id,
			String username,
			String displayName,
			boolean owner,
			boolean active,
			boolean online,
			Instant lastSeenAt,
			Instant createdAt
	) {}

	public record AdminUserCourseItemDto(
			String id,
			String code,
			String name,
			boolean active,
			int sectionCount,
			int packageCount
	) {}

	public record AdminUserAttemptItemDto(
			String attemptId,
			String packageId,
			String packageTitle,
			String course,
			String section,
			String status,
			Double scoreEarned,
			Double scoreMax,
			Double scorePercent,
			int elapsedSeconds,
			Instant updatedAt,
			Instant submittedAt
	) {}

	public record AdminUserDetailDto(
			String id,
			String username,
			String displayName,
			boolean owner,
			boolean active,
			boolean online,
			Instant lastSeenAt,
			Instant createdAt,
			int totalCourses,
			int totalPackages,
			int completedAttempts,
			int inProgressAttempts,
			Double averageScorePercent,
			List<AdminUserCourseItemDto> courses,
			List<AdminUserAttemptItemDto> attempts
	) {}

	public record ToggleUserActiveRequest(boolean active) {}

	public record UpdateUserPasswordRequest(String newPassword) {}
}
