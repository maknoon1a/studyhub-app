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
		name = "quiz_attempts",
		indexes = {
			@Index(name = "idx_attempt_owner_pkg", columnList = "owner_user_id, package_id"),
			@Index(name = "idx_attempt_owner_status", columnList = "owner_user_id, status"),
			@Index(name = "idx_attempt_owner_course", columnList = "owner_user_id, course, section")
		}
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class QuizAttemptEntity {

	@Id
	@Column(length = 128)
	private String id;

	@Column(name = "owner_user_id", nullable = false, length = 64)
	private String ownerUserId;

	@Column(name = "package_id", nullable = false, length = 128)
	private String packageId;

	@Column(nullable = false, length = 64)
	private String course;

	@Column(nullable = false, length = 64)
	private String section;

	/** IN_PROGRESS or SUBMITTED */
	@Column(nullable = false, length = 24)
	private String status;

	@Column(name = "source_attempt_id", length = 128)
	private String sourceAttemptId;

	@Column(name = "question_order_json", nullable = false, columnDefinition = "TEXT")
	private String questionOrderJson;

	@Column(name = "option_orders_json", nullable = false, columnDefinition = "TEXT")
	private String optionOrdersJson;

	@Column(name = "config_json", nullable = false, columnDefinition = "TEXT")
	private String configJson;

	@Column(name = "started_at", nullable = false)
	private Instant startedAt;

	@Column(name = "ends_at")
	private Instant endsAt;

	@Column(name = "paused_at")
	private Instant pausedAt;

	@Column(name = "total_paused_ms", nullable = false)
	private long totalPausedMs;

	@Column(name = "submitted_at")
	private Instant submittedAt;

	@Column(name = "elapsed_seconds", nullable = false)
	private int elapsedSeconds;

	@Column(name = "current_index", nullable = false)
	private int currentIndex;

	@Column(name = "answers_json", nullable = false, columnDefinition = "TEXT")
	private String answersJson;

	@Column(name = "flags_json", nullable = false, columnDefinition = "TEXT")
	private String flagsJson;

	@Column(name = "scratchpad_json", nullable = false, columnDefinition = "TEXT")
	private String scratchpadJson;

	@Column(name = "self_grades_json", nullable = false, columnDefinition = "TEXT")
	private String selfGradesJson;

	@Column(name = "score_earned")
	private Double scoreEarned;

	@Column(name = "score_max")
	private Double scoreMax;

	@Column(name = "score_breakdown_json", columnDefinition = "TEXT")
	private String scoreBreakdownJson;

	@Column(nullable = false)
	private int revision;

	@Column(name = "updated_at", nullable = false)
	private Instant updatedAt;

	@PrePersist
	void onCreate() {
		Instant now = Instant.now();
		if (startedAt == null) startedAt = now;
		updatedAt = now;
	}

	@PreUpdate
	void onUpdate() {
		updatedAt = Instant.now();
	}
}
