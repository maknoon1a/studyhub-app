package com.studyhub.dto;

import java.time.Instant;

public final class AuthDtos {
	private AuthDtos() {}

	public record RegisterRequest(String username, String displayName, String password) {}

	public record LoginRequest(String username, String password) {}

	public record UserDto(String id, String username, String displayName, Instant createdAt) {}

	public record AuthResponse(String token, UserDto user) {}
}
