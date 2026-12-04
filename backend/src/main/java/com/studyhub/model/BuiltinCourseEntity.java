package com.studyhub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "builtin_courses")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BuiltinCourseEntity {

	@Id
	@Column(length = 32)
	private String code;

	@Column(nullable = false, length = 48)
	private String slug;

	@Column(nullable = false, length = 160)
	private String name;

	@Column(name = "sections_json", nullable = false, columnDefinition = "TEXT")
	private String sectionsJson;

	@Column(name = "sort_order", nullable = false)
	@Builder.Default
	private int sortOrder = 0;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@PrePersist
	@PreUpdate
	void onTouch() {
		updatedAt = Instant.now();
	}
}
