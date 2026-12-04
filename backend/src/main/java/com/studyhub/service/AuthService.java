package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.auth.JwtService;
import com.studyhub.common.ConflictException;
import com.studyhub.common.UnauthorizedException;
import com.studyhub.dto.AuthDtos.AuthResponse;
import com.studyhub.dto.AuthDtos.LoginRequest;
import com.studyhub.dto.AuthDtos.RegisterRequest;
import com.studyhub.dto.AuthDtos.UserDto;
import com.studyhub.model.UserEntity;
import com.studyhub.repository.UserRepository;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuthService {

	private static final Pattern USERNAME_PATTERN = Pattern.compile("^[a-z0-9._-]{3,32}$");
	private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

	private final UserRepository userRepository;
	private final JwtService jwtService;
	private final SeedService seedService;

	@Transactional
	public AuthResponse register(RegisterRequest req) {
		String rawUser = req.username() == null ? "" : req.username().trim().toLowerCase(Locale.ROOT);
		if (!USERNAME_PATTERN.matcher(rawUser).matches()) {
			throw new IllegalArgumentException(
					"Username harus 3–32 karakter dan hanya boleh huruf kecil, angka, titik, garis bawah, atau strip.");
		}
		if (userRepository.existsByUsernameIgnoreCase(rawUser)) {
			throw new ConflictException("Username \"" + rawUser + "\" sudah digunakan. Pilih username lain.");
		}
		String password = req.password() == null ? "" : req.password();
		if (password.length() < 6) {
			throw new IllegalArgumentException("Password minimal 6 karakter.");
		}
		String displayName = (req.displayName() != null && !req.displayName().isBlank())
				? req.displayName().trim()
				: rawUser;
		if (displayName.length() > 80) {
			displayName = displayName.substring(0, 80);
		}

		UserEntity user = UserEntity.builder()
				.id("usr-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12))
				.username(rawUser)
				.displayName(displayName)
				.passwordHash(passwordEncoder.encode(password))
				.build();
		user = userRepository.save(user);

		// Bootstrap all default courses and generated packages for the new user
		seedService.seedForUser(user.getId());

		String token = jwtService.issueToken(user.getId(), user.getUsername(), user.getDisplayName());
		return new AuthResponse(token, toDto(user));
	}

	@Transactional(readOnly = true)
	public AuthResponse login(LoginRequest req) {
		String rawUser = req.username() == null ? "" : req.username().trim().toLowerCase(Locale.ROOT);
		String password = req.password() == null ? "" : req.password();
		if (rawUser.isEmpty() || password.isEmpty()) {
			throw new UnauthorizedException("Username dan password wajib diisi.");
		}
		UserEntity user = userRepository.findByUsernameIgnoreCase(rawUser)
				.orElseThrow(() -> new UnauthorizedException("Username atau password salah."));
		if (!passwordEncoder.matches(password, user.getPasswordHash())) {
			throw new UnauthorizedException("Username atau password salah.");
		}
		String token = jwtService.issueToken(user.getId(), user.getUsername(), user.getDisplayName());
		return new AuthResponse(token, toDto(user));
	}

	@Transactional(readOnly = true)
	public UserDto me() {
		String userId = AuthContext.requireUserId();
		UserEntity user = userRepository.findById(userId)
				.orElseThrow(() -> new UnauthorizedException("Akun tidak ditemukan."));
		return toDto(user);
	}

	private static UserDto toDto(UserEntity u) {
		return new UserDto(u.getId(), u.getUsername(), u.getDisplayName(), u.getCreatedAt());
	}
}
