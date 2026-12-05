package com.studyhub.controller;

import com.studyhub.common.BaseResponse;
import com.studyhub.dto.AdminUserDtos.AdminUserCardDto;
import com.studyhub.dto.AdminUserDtos.AdminUserDetailDto;
import com.studyhub.dto.AdminUserDtos.AdminUsersOverviewDto;
import com.studyhub.dto.AdminUserDtos.ToggleUserActiveRequest;
import com.studyhub.dto.AdminUserDtos.UpdateUserPasswordRequest;
import com.studyhub.service.AdminUserService;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/admin/users")
@RequiredArgsConstructor
public class AdminUserController {

	private final AdminUserService adminUserService;

	@GetMapping
	public BaseResponse<AdminUsersOverviewDto> listUsers() {
		return BaseResponse.ok(adminUserService.listUsers());
	}

	@GetMapping("/{userId}")
	public BaseResponse<AdminUserDetailDto> getUserDetail(@PathVariable String userId) {
		return BaseResponse.ok(adminUserService.getUserDetail(userId));
	}

	@PatchMapping("/{userId}/active")
	public BaseResponse<AdminUserCardDto> setUserActive(
			@PathVariable String userId,
			@RequestBody ToggleUserActiveRequest request
	) {
		AdminUserCardDto updated = adminUserService.setUserActive(userId, request.active());
		String msg = request.active() ? "User account reactivated." : "User account deactivated (data preserved).";
		return BaseResponse.ok(msg, updated);
	}

	@PutMapping("/{userId}/password")
	public BaseResponse<Void> updatePassword(
			@PathVariable String userId,
			@RequestBody UpdateUserPasswordRequest request
	) {
		adminUserService.updateUserPassword(userId, request.newPassword());
		return BaseResponse.ok("User password updated.", null);
	}

	@GetMapping("/{userId}/export")
	public BaseResponse<Map<String, Object>> exportUserBackup(@PathVariable String userId) {
		return BaseResponse.ok(adminUserService.exportUserBackup(userId));
	}

	@DeleteMapping("/{userId}")
	public BaseResponse<Void> deleteUser(@PathVariable String userId) {
		adminUserService.deleteUser(userId);
		return BaseResponse.ok("User account permanently deleted.", null);
	}
}
