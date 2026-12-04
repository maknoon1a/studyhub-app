package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.common.ConflictException;
import com.studyhub.common.ResourceNotFoundException;
import com.studyhub.dto.MediaAssetDto;
import com.studyhub.model.MediaAssetEntity;
import com.studyhub.repository.MediaAssetRepository;
import java.io.IOException;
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

	@Transactional(readOnly = true)
	public List<MediaAssetDto> listAll() {
		String userId = AuthContext.requireUserId();
		return repository.findByOwnerUserIdIsNullOrOwnerUserId(userId).stream()
				.sorted(Comparator.comparing(MediaAssetEntity::getCreatedAt).reversed())
				.map(this::toDto)
				.toList();
	}

	@Transactional(readOnly = true)
	public MediaAssetEntity getEntityByName(String name) {
		return repository.findByName(name)
				.orElseThrow(() -> new ResourceNotFoundException("Aset gambar tidak ditemukan: " + name));
	}

	@Transactional
	public MediaAssetDto upload(MultipartFile file, String preferredName) {
		String userId = AuthContext.requireUserId();
		if (file == null || file.isEmpty()) {
			throw new IllegalArgumentException("File gambar tidak boleh kosong.");
		}
		if (file.getSize() > MAX_BYTES) {
			throw new IllegalArgumentException("Ukuran gambar melebihi batas maksimum 10 MB.");
		}
		String contentType = file.getContentType();
		if (contentType == null || !contentType.toLowerCase(Locale.ROOT).startsWith("image/")) {
			throw new IllegalArgumentException("Hanya file gambar (PNG, JPG, WEBP, GIF, SVG) yang didukung.");
		}

		String rawName = (preferredName != null && !preferredName.isBlank())
				? preferredName
				: file.getOriginalFilename();
		String cleanName = sanitizeName(rawName);

		byte[] bytes;
		try {
			bytes = file.getBytes();
		} catch (IOException e) {
			throw new IllegalArgumentException("Gagal membaca isi file gambar.");
		}

		MediaAssetEntity existing = repository.findByName(cleanName).orElse(null);
		if (existing != null && !userId.equals(existing.getOwnerUserId())) {
			throw new ConflictException("Nama aset \"" + cleanName + "\" sudah digunakan. Gunakan nama lain.");
		}

		MediaAssetEntity entity = existing != null
				? existing
				: MediaAssetEntity.builder()
						.id("ast-" + UUID.randomUUID().toString().substring(0, 10))
						.ownerUserId(userId)
						.name(cleanName)
						.build();
		entity.setMimeType(contentType);
		entity.setData(bytes);
		entity.setSizeBytes(bytes.length);
		return toDto(repository.save(entity));
	}

	@Transactional
	public void deleteByName(String name) {
		String userId = AuthContext.requireUserId();
		MediaAssetEntity entity = repository.findByName(name)
				.orElseThrow(() -> new ResourceNotFoundException("Aset gambar tidak ditemukan: " + name));
		if (entity.getOwnerUserId() == null) {
			throw new IllegalArgumentException("Aset gambar bawaan tidak dapat dihapus.");
		}
		if (!userId.equals(entity.getOwnerUserId())) {
			throw new ResourceNotFoundException("Aset gambar tidak ditemukan: " + name);
		}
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
		return new MediaAssetDto(
				e.getId(),
				e.getName(),
				e.getMimeType(),
				e.getSizeBytes(),
				"asset:" + e.getName(),
				"/api/assets/" + e.getName(),
				e.getCreatedAt()
		);
	}
}
