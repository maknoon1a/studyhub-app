package com.studyhub.controller;

import com.studyhub.common.BaseResponse;
import com.studyhub.dto.PackageDto;
import com.studyhub.dto.PackageSummaryDto;
import com.studyhub.service.PracticePackageService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/packages")
@RequiredArgsConstructor
public class PracticePackageController {

	private final PracticePackageService service;

	@GetMapping
	public BaseResponse<List<PackageSummaryDto>> list(
			@RequestParam(required = false) String course,
			@RequestParam(required = false) String section) {
		return BaseResponse.ok(service.listSummaries(course, section));
	}

	@GetMapping("/{id}")
	public BaseResponse<PackageDto> get(@PathVariable String id) {
		return BaseResponse.ok(service.getById(id));
	}

	@PostMapping("/import")
	public BaseResponse<List<PackageDto>> importPackages(
			@RequestBody List<PackageDto> packages,
			@RequestParam(value = "syncToBuiltin", defaultValue = "false") boolean syncToBuiltin) {
		List<PackageDto> saved = service.importPackages(packages, syncToBuiltin);
		return BaseResponse.created(saved.size() + " package(s) saved.", saved);
	}

	@PutMapping("/{id}")
	public BaseResponse<PackageDto> update(
			@PathVariable String id,
			@RequestBody PackageDto dto,
			@RequestParam(value = "syncToBuiltin", defaultValue = "false") boolean syncToBuiltin) {
		return BaseResponse.ok("Package updated.", service.update(id, dto, syncToBuiltin));
	}

	@DeleteMapping("/{id}")
	public BaseResponse<Void> delete(
			@PathVariable String id,
			@RequestParam(value = "syncToBuiltin", defaultValue = "false") boolean syncToBuiltin) {
		service.delete(id, syncToBuiltin);
		return BaseResponse.ok("Package deleted.", null);
	}
}
