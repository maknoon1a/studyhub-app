package com.studyhub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
		name = "app_users",
		uniqueConstraints = {
			@UniqueConstraint(name = "uk_app_users_username", columnNames = {"username"})
		}
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserEntity {

	@Id
	@Column(length = 64)
	private String id;

	/** Lowercase canonical unique username. */
	@Column(nullable = false, unique = true, length = 32)
	private String username;

	@Column(name = "display_name", nullable = false, length = 80)
	private String displayName;

	@Column(name = "password_hash", nullable = false, length = 128)
	private String passwordHash;

	@Column(nullable = false, columnDefinition = "boolean not null default true")
	@Builder.Default
	private boolean active = true;

	@Column(name = "logged_out", nullable = false, columnDefinition = "boolean not null default false")
	@Builder.Default
	private boolean loggedOut = false;

	@Column(name = "last_seen_at")
	private Instant lastSeenAt;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (createdAt == null) createdAt = Instant.now();
	}
}
