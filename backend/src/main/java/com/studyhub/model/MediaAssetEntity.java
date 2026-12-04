package com.studyhub.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(
		name = "media_assets",
		indexes = {
			@Index(name = "idx_media_owner_name", columnList = "owner_user_id, name")
		}
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class MediaAssetEntity {

	@Id
	@Column(length = 128)
	private String id;

	/** Null for shared protected built-in assets; user ID for user-uploaded assets. */
	@Column(name = "owner_user_id", length = 64)
	private String ownerUserId;

	@Column(nullable = false, length = 255)
	private String name;

	@Column(name = "mime_type", nullable = false, length = 128)
	private String mimeType;

	@Column(nullable = false, columnDefinition = "BYTEA")
	private byte[] data;

	@Column(name = "size_bytes", nullable = false)
	private long sizeBytes;

	@Column(name = "created_at", nullable = false, updatable = false)
	private Instant createdAt;

	@PrePersist
	void onCreate() {
		if (createdAt == null) createdAt = Instant.now();
	}
}
