package com.studyhub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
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
		name = "user_courses",
		uniqueConstraints = {
			@UniqueConstraint(name = "uk_user_course_code", columnNames = {"owner_user_id", "code"}),
			@UniqueConstraint(name = "uk_user_course_slug", columnNames = {"owner_user_id", "slug"})
		},
		indexes = {
			@Index(name = "idx_user_course_owner", columnList = "owner_user_id, sort_order")
		}
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class UserCourseEntity {

	@Id
	@Column(length = 64)
	private String id;

	@Column(name = "owner_user_id", nullable = false, length = 64)
	private String ownerUserId;

	@Column(nullable = false, length = 32)
	private String code;

	@Column(nullable = false, length = 64)
	private String slug;

	@Column(nullable = false, length = 160)
	private String name;

	/** JSON array of { "id": "latihan-scele", "label": "Latihan SCELE" } */
	@Column(name = "sections_json", nullable = false, columnDefinition = "TEXT")
	private String sectionsJson;

	@Column(nullable = false)
	private boolean active;

	@Column(name = "sort_order", nullable = false)
	private int sortOrder;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		if (createdAt == null) createdAt = now;
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}
}
