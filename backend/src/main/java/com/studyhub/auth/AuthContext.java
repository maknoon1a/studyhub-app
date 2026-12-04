package com.studyhub.auth;

import com.studyhub.common.UnauthorizedException;

public final class AuthContext {

	public record AuthPrincipal(String userId, String username, String displayName) {}

	private static final ThreadLocal<AuthPrincipal> CURRENT = new ThreadLocal<>();

	private AuthContext() {}

	public static void set(AuthPrincipal principal) {
		CURRENT.set(principal);
	}

	public static AuthPrincipal get() {
		return CURRENT.get();
	}

	public static AuthPrincipal require() {
		AuthPrincipal p = CURRENT.get();
		if (p == null) {
			throw new UnauthorizedException("Silakan login terlebih dahulu.");
		}
		return p;
	}

	public static String requireUserId() {
		return require().userId();
	}

	public static void clear() {
		CURRENT.remove();
	}
}
