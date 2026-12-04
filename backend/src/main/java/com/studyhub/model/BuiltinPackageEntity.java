package com.studyhub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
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
@Table(
		name = "builtin_packages",
		indexes = {
			@Index(name = "idx_builtin_pkg_course_sec", columnList = "course, section")
		}
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BuiltinPackageEntity {

	@Id
	@Column(length = 128)
	private String id;

	@Column(nullable = false, length = 64)
	private String course;

	@Column(nullable = false, length = 64)
	private String section;

	@Column(nullable = false, length = 255)
	private String title;

	@Column(nullable = false, columnDefinition = "TEXT")
	private String description;

	@Column(name = "suggested_minutes", nullable = false)
	private int suggestedMinutes;

	@Column(name = "topics_json", nullable = false, columnDefinition = "TEXT")
	private String topicsJson;

	@Column(nullable = false, length = 16)
	private String difficulty;

	@Column(name = "allow_open_book", nullable = false)
	private boolean allowOpenBook;

	@Column(name = "cheat_sheet", columnDefinition = "TEXT")
	private String cheatSheet;

	@Column(name = "questions_json", nullable = false, columnDefinition = "TEXT")
	private String questionsJson;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@PrePersist
	@PreUpdate
	void onTouch() {
		updatedAt = Instant.now();
	}
}
