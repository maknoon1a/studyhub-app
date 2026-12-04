package com.studyhub.dto;

import java.time.Instant;

public final class AuthDtos {
	private AuthDtos() {}

	public record RegisterRequest(String username, String displayName, String password) {}

	public record LoginRequest(String username, String password) {}

	public record UserDto(
			String id,
			String username,
			String displayName,
			boolean owner,
			Instant createdAt
	) {}

	public record AuthResponse(String token, UserDto user) {}

	public record AuthConfigDto(boolean registrationOpen) {}

	public record PresenceSummaryDto(
			long totalUsers,
			long activeUsers,
			long onlineUsers
	) {}
}
