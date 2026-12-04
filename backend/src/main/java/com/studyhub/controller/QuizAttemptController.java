package com.studyhub.controller;

import com.studyhub.common.BaseResponse;
import com.studyhub.dto.AttemptDto;
import com.studyhub.dto.CreateAttemptRequest;
import com.studyhub.dto.SaveAttemptRequest;
import com.studyhub.dto.SelfGradeRequest;
import com.studyhub.dto.SubmitAttemptRequest;
import com.studyhub.service.QuizAttemptService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class QuizAttemptController {

	private final QuizAttemptService service;

	@PostMapping("/api/attempts")
	public BaseResponse<AttemptDto> create(@RequestBody CreateAttemptRequest req) {
		return BaseResponse.created("Attempt dimulai", service.create(req));
	}

	@GetMapping("/api/attempts")
	public BaseResponse<List<AttemptDto>> list(@RequestParam(required = false) String packageId) {
		List<AttemptDto> data = (packageId != null && !packageId.isBlank())
				? service.listByPackage(packageId)
				: service.listAll();
		return BaseResponse.ok(data);
	}

	@GetMapping("/api/packages/{id}/attempts")
	public BaseResponse<List<AttemptDto>> listByPackage(@PathVariable String id) {
		return BaseResponse.ok(service.listByPackage(id));
	}

	@GetMapping("/api/attempts/{id}")
	public BaseResponse<AttemptDto> get(@PathVariable String id) {
		return BaseResponse.ok(service.getById(id));
	}

	@PatchMapping("/api/attempts/{id}")
	public BaseResponse<AttemptDto> autosave(@PathVariable String id, @RequestBody SaveAttemptRequest req) {
		return BaseResponse.ok("Tersimpan", service.autosave(id, req));
	}

	@PostMapping("/api/attempts/{id}/submit")
	public BaseResponse<AttemptDto> submit(@PathVariable String id, @RequestBody SubmitAttemptRequest req) {
		return BaseResponse.ok("Attempt dikumpulkan", service.submit(id, req));
	}

	@PatchMapping("/api/attempts/{id}/self-grade")
	public BaseResponse<AttemptDto> selfGrade(@PathVariable String id, @RequestBody SelfGradeRequest req) {
		return BaseResponse.ok("Penilaian alasan disimpan", service.updateSelfGrade(id, req));
	}

	@DeleteMapping("/api/attempts/{id}")
	public BaseResponse<Void> delete(@PathVariable String id) {
		service.delete(id);
		return BaseResponse.ok("Attempt dihapus", null);
	}
}
