package com.studyhub.auth;

import com.studyhub.common.ForbiddenException;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

@Component
public class OwnerPolicy {

	private final String ownerUsername;
	private final Set<String> reservedUsernames;

	public OwnerPolicy(
			@Value("${app.auth.owner-username:omarmaknoon}") String ownerUsername,
			@Value("${app.auth.reserved-usernames:omarmaknoon}") String reservedRaw
	) {
		this.ownerUsername = ownerUsername == null ? "" : ownerUsername.trim().toLowerCase(Locale.ROOT);
		this.reservedUsernames = new LinkedHashSet<>();
		if (reservedRaw != null && !reservedRaw.isBlank()) {
			Arrays.stream(reservedRaw.split(","))
					.map(s -> s.trim().toLowerCase(Locale.ROOT))
					.filter(s -> !s.isEmpty())
					.forEach(this.reservedUsernames::add);
		}
		if (!this.ownerUsername.isEmpty()) {
			this.reservedUsernames.add(this.ownerUsername);
		}
	}

	public String getOwnerUsername() {
		return ownerUsername;
	}

	public boolean isReservedUsername(String username) {
		if (username == null) return false;
		return reservedUsernames.contains(username.trim().toLowerCase(Locale.ROOT));
	}

	public boolean isOwner(String username) {
		if (ownerUsername.isEmpty() || username == null) return false;
		return ownerUsername.equalsIgnoreCase(username.trim());
	}

	public boolean isCurrentUserOwner() {
		AuthContext.AuthPrincipal principal = AuthContext.get();
		return principal != null && isOwner(principal.username());
	}

	public void requireOwner() {
		if (!isCurrentUserOwner()) {
			throw new ForbiddenException("This action is restricted to the application owner.");
		}
	}
}
