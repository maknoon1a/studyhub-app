package com.studyhub.controller;

import com.studyhub.common.BaseResponse;
import com.studyhub.dto.MediaAssetDto;
import com.studyhub.model.MediaAssetEntity;
import com.studyhub.service.MediaAssetService;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.springframework.http.CacheControl;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/assets")
@RequiredArgsConstructor
public class MediaAssetController {

	private final MediaAssetService service;

	@GetMapping
	public BaseResponse<List<MediaAssetDto>> list() {
		return BaseResponse.ok(service.listAll());
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	public BaseResponse<MediaAssetDto> upload(
			@RequestParam("file") MultipartFile file,
			@RequestParam(value = "name", required = false) String name,
			@RequestParam(value = "asBuiltin", defaultValue = "false") boolean asBuiltin) {
		return BaseResponse.created("Aset gambar diunggah", service.upload(file, name, asBuiltin));
	}

	@GetMapping("/{name}")
	public ResponseEntity<byte[]> getByName(
			@PathVariable String name,
			@RequestParam(value = "u", required = false) String viewerUserId) {
		MediaAssetEntity asset = service.getEntityByName(name, viewerUserId);
		return ResponseEntity.ok()
				.contentType(MediaType.parseMediaType(asset.getMimeType()))
				.cacheControl(CacheControl.maxAge(1, TimeUnit.DAYS))
				.body(asset.getData());
	}

	@DeleteMapping("/{name}")
	public BaseResponse<Void> delete(
			@PathVariable String name,
			@RequestParam(value = "builtIn", defaultValue = "false") boolean builtIn) {
		service.deleteByName(name, builtIn);
		return BaseResponse.ok("Aset gambar dihapus", null);
	}
}
