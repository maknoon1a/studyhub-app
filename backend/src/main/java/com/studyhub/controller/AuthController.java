package com.studyhub.controller;

import com.studyhub.common.BaseResponse;
import com.studyhub.dto.AuthDtos.AuthResponse;
import com.studyhub.dto.AuthDtos.LoginRequest;
import com.studyhub.dto.AuthDtos.RegisterRequest;
import com.studyhub.dto.AuthDtos.UserDto;
import com.studyhub.service.AuthService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

	private final AuthService authService;

	@PostMapping("/register")
	public ResponseEntity<BaseResponse<AuthResponse>> register(@RequestBody RegisterRequest request) {
		AuthResponse res = authService.register(request);
		return ResponseEntity.status(HttpStatus.CREATED)
				.body(BaseResponse.created("Akun berhasil dibuat", res));
	}

	@PostMapping("/login")
	public BaseResponse<AuthResponse> login(@RequestBody LoginRequest request) {
		return BaseResponse.ok("Login berhasil", authService.login(request));
	}

	@GetMapping("/me")
	public BaseResponse<UserDto> me() {
		return BaseResponse.ok(authService.me());
	}

	@PostMapping("/logout")
	public BaseResponse<Void> logout() {
		return BaseResponse.ok("Logout berhasil", null);
	}
}
