package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.auth.OwnerPolicy;
import com.studyhub.common.ForbiddenException;
import com.studyhub.common.ResourceNotFoundException;
import com.studyhub.dto.MediaAssetDto;
import com.studyhub.model.MediaAssetEntity;
import com.studyhub.repository.MediaAssetRepository;
import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
@RequiredArgsConstructor
public class MediaAssetService {

	private static final long MAX_BYTES = 10L * 1024 * 1024; // 10 MB

	private final MediaAssetRepository repository;
	private final OwnerPolicy ownerPolicy;

	/**
	 * Normal users see ONLY their own uploaded assets.
	 * Owner (omarmaknoon) sees their own assets plus built-in assets (marked builtIn=true).
	 */
	@Transactional(readOnly = true)
	public List<MediaAssetDto> listAll() {
		String userId = AuthContext.requireUserId();
		boolean isOwner = ownerPolicy.isCurrentUserOwner();
		List<MediaAssetEntity> entities = isOwner
				? repository.findByOwnerUserIdIsNullOrOwnerUserId(userId)
				: repository.findByOwnerUserId(userId);
		return entities.stream()
				.sorted(Comparator.comparing((MediaAssetEntity e) -> e.getOwnerUserId() == null)
						.thenComparing(MediaAssetEntity::getCreatedAt, Comparator.reverseOrder()))
				.map(this::toDto)
				.toList();
	}

	/**
	 * Resolves an image asset for rendering.
	 * If viewerUserId is provided, prefers that user's own asset before falling back to protected built-in assets.
	 */
	@Transactional(readOnly = true)
	public MediaAssetEntity getEntityByName(String name, String viewerUserId) {
		if (viewerUserId != null && !viewerUserId.isBlank()) {
			MediaAssetEntity owned = repository.findByOwnerUserIdAndName(viewerUserId.trim(), name).orElse(null);
			if (owned != null) return owned;
		}
		MediaAssetEntity builtin = repository.findByOwnerUserIdIsNullAndName(name).orElse(null);
		if (builtin != null) return builtin;
		return repository.findFirstByName(name)
				.orElseThrow(() -> new ResourceNotFoundException("Image asset not found: " + name));
	}

	@Transactional
	public MediaAssetDto upload(MultipartFile file, String preferredName, boolean asBuiltin) {
		String userId = AuthContext.requireUserId();
		if (asBuiltin && !ownerPolicy.isCurrentUserOwner()) {
			throw new ForbiddenException("Only the owner can upload built-in image assets.");
		}
		if (file == null || file.isEmpty()) {
			throw new IllegalArgumentException("Image file cannot be empty.");
		}
		if (file.getSize() > MAX_BYTES) {
			throw new IllegalArgumentException("Image size exceeds the 10 MB limit.");
		}
		String contentType = file.getContentType();
		if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
			throw new IllegalArgumentException("Only image files (PNG, JPG, WEBP, GIF, SVG) are supported.");
		}

		String rawName = (preferredName != null && !preferredName.isBlank())
				? preferredName
				: file.getOriginalFilename();
		String cleanName = sanitizeName(rawName);

		byte[] bytes;
		try {
			bytes = file.getBytes();
		} catch (IOException e) {
			throw new IllegalArgumentException("Failed to read image file contents.");
		}

		String targetOwner = asBuiltin ? null : userId;
		MediaAssetEntity existing = targetOwner == null
				? repository.findByOwnerUserIdIsNullAndName(cleanName).orElse(null)
				: repository.findByOwnerUserIdAndName(targetOwner, cleanName).orElse(null);

		MediaAssetEntity entity = existing != null
				? existing
				: MediaAssetEntity.builder()
						.id("ast-" + UUID.randomUUID().toString().replace("-", "").substring(0, 10))
						.ownerUserId(targetOwner)
						.name(cleanName)
						.build();
		entity.setMimeType(contentType);
		entity.setData(bytes);
		entity.setSizeBytes(bytes.length);
		return toDto(repository.save(entity));
	}

	@Transactional
	public void deleteByName(String name, boolean builtIn) {
		String userId = AuthContext.requireUserId();
		if (builtIn) {
			ownerPolicy.requireOwner();
			MediaAssetEntity entity = repository.findByOwnerUserIdIsNullAndName(name)
					.orElseThrow(() -> new ResourceNotFoundException("Built-in image asset not found: " + name));
			repository.delete(entity);
			return;
		}
		MediaAssetEntity entity = repository.findByOwnerUserIdAndName(userId, name)
				.orElseThrow(() -> new ResourceNotFoundException("Image asset not found or is a protected built-in asset."));
		repository.delete(entity);
	}

	private String sanitizeName(String raw) {
		String base = (raw == null || raw.isBlank()) ? "gambar-" + System.currentTimeMillis() + ".png" : raw.trim();
		base = base.replace('\\', '/');
		int slash = base.lastIndexOf('/');
		if (slash >= 0) base = base.substring(slash + 1);
		String cleaned = base.toLowerCase(Locale.ROOT)
				.replaceAll("[^a-z0-9._-]", "-")
				.replaceAll("-{2,}", "-")
				.replaceAll("^[-.]+|[-.]+$", "");
		if (cleaned.isEmpty()) {
			cleaned = "gambar-" + UUID.randomUUID().toString().substring(0, 6) + ".png";
		}
		return cleaned;
	}

	private MediaAssetDto toDto(MediaAssetEntity e) {
		boolean builtIn = e.getOwnerUserId() == null;
		String encodedName = URLEncoder.encode(e.getName(), StandardCharsets.UTF_8).replace("+", "%20");
		String url = builtIn
				? "/api/assets/" + encodedName
				: "/api/assets/" + encodedName + "?u=" + URLEncoder.encode(e.getOwnerUserId(), StandardCharsets.UTF_8);
		return new MediaAssetDto(
				e.getId(),
				e.getName(),
				e.getMimeType(),
				e.getSizeBytes(),
				"asset:" + e.getName(),
				url,
				builtIn,
				e.getCreatedAt()
		);
	}
}
