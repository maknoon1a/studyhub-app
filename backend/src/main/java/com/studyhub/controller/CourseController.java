package com.studyhub.controller;

import com.studyhub.common.BaseResponse;
import com.studyhub.dto.CourseDtos.BuiltinCourseCatalogDto;
import com.studyhub.dto.CourseDtos.CourseDto;
import com.studyhub.dto.CourseDtos.CreateCourseRequest;
import com.studyhub.dto.CourseDtos.InstallBuiltinsRequest;
import com.studyhub.dto.CourseDtos.InstallBuiltinsResult;
import com.studyhub.dto.CourseDtos.ToggleCourseActiveRequest;
import com.studyhub.dto.CourseDtos.UpdateCourseRequest;
import com.studyhub.service.CourseService;
import com.studyhub.service.SeedService;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * Per-user course management (add, edit, activate/deactivate, plus built-in catalog installer).
 * Intentionally exposes NO user-course delete endpoint so deactivated courses keep all their packages intact.
 */
@RestController
@RequestMapping("/api/courses")
@RequiredArgsConstructor
public class CourseController {

	private final CourseService courseService;
	private final SeedService seedService;

	@GetMapping
	public BaseResponse<List<CourseDto>> list() {
		return BaseResponse.ok(courseService.listMyCourses());
	}

	@GetMapping("/builtins")
	public BaseResponse<List<BuiltinCourseCatalogDto>> listBuiltins() {
		return BaseResponse.ok(seedService.listBuiltinCatalogForCurrentUser());
	}

	@PostMapping("/builtins/install")
	public BaseResponse<InstallBuiltinsResult> installBuiltins(
			@RequestBody(required = false) InstallBuiltinsRequest request
	) {
		List<String> codes = request == null ? null : request.codes();
		InstallBuiltinsResult result = seedService.installBuiltinsForCurrentUser(codes);
		return BaseResponse.ok("Paket bawaan berhasil ditambahkan", result);
	}

	@DeleteMapping("/builtins/{code}")
	public BaseResponse<Void> removeFromBuiltin(@PathVariable String code) {
		seedService.removeBuiltinCourse(code);
		return BaseResponse.ok("Mata kuliah dihapus dari katalog bawaan", null);
	}

	@PostMapping
	public ResponseEntity<BaseResponse<CourseDto>> create(@RequestBody CreateCourseRequest request) {
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(BaseResponse.created("Mata kuliah berhasil ditambahkan", courseService.create(request)));
	}

	@PutMapping("/{id}")
	public BaseResponse<CourseDto> update(@PathVariable String id, @RequestBody UpdateCourseRequest request) {
		return BaseResponse.ok("Mata kuliah diperbarui", courseService.update(id, request));
	}

	@PatchMapping("/{id}/active")
	public BaseResponse<CourseDto> setActive(
			@PathVariable String id,
			@RequestBody ToggleCourseActiveRequest request
	) {
		CourseDto updated = courseService.setActive(id, request.active());
		String msg = request.active() ? "Course activated" : "Course deactivated";
		return BaseResponse.ok(msg, updated);
	}

	@DeleteMapping("/{id}")
	public BaseResponse<Void> delete(@PathVariable String id) {
		courseService.deleteMyCourse(id);
		return BaseResponse.ok("Course removed from your account", null);
	}
}
