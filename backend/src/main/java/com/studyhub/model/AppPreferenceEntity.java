package com.studyhub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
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
		name = "app_preferences",
		uniqueConstraints = {
			@UniqueConstraint(name = "uk_pref_owner_key", columnNames = {"owner_user_id", "pref_key"})
		}
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AppPreferenceEntity {

	@Id
	@Column(length = 192)
	private String id;

	@Column(name = "owner_user_id", nullable = false, length = 64)
	private String ownerUserId;

	@Column(name = "pref_key", nullable = false, length = 128)
	private String prefKey;

	@Column(name = "pref_value_json", nullable = false, columnDefinition = "TEXT")
	private String prefValueJson;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@PrePersist
	@PreUpdate
	void touch() {
		if (id == null && ownerUserId != null && prefKey != null) {
			id = ownerUserId + "::" + prefKey;
		}
		updatedAt = Instant.now();
	}
}
