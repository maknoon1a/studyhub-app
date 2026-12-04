package com.studyhub.dto;

import java.time.Instant;

public record MediaAssetDto(
		String id,
		String name,
		String mimeType,
		long sizeBytes,
		String reference,
		String url,
		boolean builtIn,
		Instant createdAt
) {}
