package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.auth.JwtService;
import com.studyhub.auth.OwnerPolicy;
import com.studyhub.common.ConflictException;
import com.studyhub.common.UnauthorizedException;
import com.studyhub.dto.AuthDtos.AuthConfigDto;
import com.studyhub.dto.AuthDtos.AuthResponse;
import com.studyhub.dto.AuthDtos.LoginRequest;
import com.studyhub.dto.AuthDtos.PresenceSummaryDto;
import com.studyhub.dto.AuthDtos.RegisterRequest;
import com.studyhub.dto.AuthDtos.UserDto;
import com.studyhub.model.UserEntity;
import com.studyhub.repository.UserRepository;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class AuthService {

	public static final Duration ONLINE_WINDOW = Duration.ofMinutes(3);
	private static final long TOUCH_THROTTLE_SECONDS = 25L;
	private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s");

	private final BCryptPasswordEncoder passwordEncoder = new BCryptPasswordEncoder();
	private final UserRepository userRepository;
	private final JwtService jwtService;
	private final OwnerPolicy ownerPolicy;
	private final String ownerDisplayName;
	private final String ownerPassword;

	public AuthService(
			UserRepository userRepository,
			JwtService jwtService,
			OwnerPolicy ownerPolicy,
			@Value("${app.auth.owner-display-name:Omar}") String ownerDisplayName,
			@Value("${app.auth.owner-password:}") String ownerPassword
	) {
		this.userRepository = userRepository;
		this.jwtService = jwtService;
		this.ownerPolicy = ownerPolicy;
		this.ownerDisplayName = (ownerDisplayName == null || ownerDisplayName.isBlank()) ? "Owner" : ownerDisplayName.trim();
		this.ownerPassword = ownerPassword == null ? "" : ownerPassword;
	}

	public AuthConfigDto getAuthConfig() {
		return new AuthConfigDto(true);
	}

	public static boolean isOnline(UserEntity user, Instant now) {
		if (user == null || !user.isActive() || user.isLoggedOut() || user.getLastSeenAt() == null) {
			return false;
		}
		return user.getLastSeenAt().isAfter(now.minus(ONLINE_WINDOW));
	}

	@Transactional
	public void ensureOwnerAccountIfConfigured() {
		String ownerUser = ownerPolicy.getOwnerUsername();
		if (ownerUser.isEmpty() || ownerPassword.length() < 6) {
			return;
		}
		if (userRepository.existsByUsernameIgnoreCase(ownerUser)) {
			return;
		}
		UserEntity owner = UserEntity.builder()
				.id("usr-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12))
				.username(ownerUser)
				.displayName(ownerDisplayName)
				.passwordHash(passwordEncoder.encode(ownerPassword))
				.active(true)
				.loggedOut(true)
				.build();
		userRepository.save(owner);
		log.info("Bootstrapped reserved owner account '{}'.", ownerUser);
	}

	@Transactional
	public AuthResponse register(RegisterRequest req) {
		String rawUser = req.username() == null ? "" : req.username().trim().toLowerCase(Locale.ROOT);
		if (rawUser.length() < 3 || rawUser.length() > 32 || WHITESPACE_PATTERN.matcher(rawUser).find()) {
			throw new IllegalArgumentException("Username must be 3–32 characters with no spaces.");
		}
		if (ownerPolicy.isReservedUsername(rawUser)) {
			throw new ConflictException("Username \"" + rawUser + "\" is reserved and cannot be registered.");
		}
		if (userRepository.existsByUsernameIgnoreCase(rawUser)) {
			throw new ConflictException("Username \"" + rawUser + "\" is already taken. Please choose another.");
		}
		String password = req.password() == null ? "" : req.password();
		if (password.length() < 6) {
			throw new IllegalArgumentException("Password must be at least 6 characters.");
		}
		String displayName = (req.displayName() != null && !req.displayName().isBlank())
				? req.displayName().trim()
				: rawUser;
		if (displayName.length() > 80) {
			displayName = displayName.substring(0, 80);
		}

		Instant now = Instant.now();
		UserEntity user = UserEntity.builder()
				.id("usr-" + UUID.randomUUID().toString().replace("-", "").substring(0, 12))
				.username(rawUser)
				.displayName(displayName)
				.passwordHash(passwordEncoder.encode(password))
				.active(true)
				.loggedOut(false)
				.lastSeenAt(now)
				.build();
		user = userRepository.save(user);

		String token = jwtService.issueToken(user.getId(), user.getUsername(), user.getDisplayName());
		return new AuthResponse(token, toDto(user));
	}

	@Transactional
	public AuthResponse login(LoginRequest req) {
		String rawUser = req.username() == null ? "" : req.username().trim().toLowerCase(Locale.ROOT);
		String password = req.password() == null ? "" : req.password();
		if (rawUser.isEmpty() || password.isEmpty()) {
			throw new UnauthorizedException("Username and password are required.");
		}
		UserEntity user = userRepository.findByUsernameIgnoreCase(rawUser)
				.orElseThrow(() -> new UnauthorizedException("Invalid username or password."));
		if (!user.isActive()) {
			throw new UnauthorizedException("This account has been deactivated by an administrator.");
		}
		if (!passwordEncoder.matches(password, user.getPasswordHash())) {
			throw new UnauthorizedException("Invalid username or password.");
		}
		user.setLastSeenAt(Instant.now());
		user.setLoggedOut(false);
		userRepository.save(user);

		String token = jwtService.issueToken(user.getId(), user.getUsername(), user.getDisplayName());
		return new AuthResponse(token, toDto(user));
	}

	@Transactional
	public void logout() {
		String userId = AuthContext.requireUserId();
		userRepository.findById(userId).ifPresent(user -> {
			user.setLoggedOut(true);
			user.setLastSeenAt(Instant.now());
			userRepository.save(user);
		});
	}

	@Transactional
	public void touchPresence(String userId) {
		userRepository.findById(userId).ifPresent(user -> {
			Instant now = Instant.now();
			if (user.isLoggedOut()
					|| user.getLastSeenAt() == null
					|| Duration.between(user.getLastSeenAt(), now).getSeconds() >= TOUCH_THROTTLE_SECONDS) {
				user.setLastSeenAt(now);
				user.setLoggedOut(false);
				userRepository.save(user);
			}
		});
	}

	@Transactional(readOnly = true)
	public PresenceSummaryDto getPresenceSummary() {
		Instant now = Instant.now();
		List<UserEntity> all = userRepository.findAll();
		long active = all.stream().filter(UserEntity::isActive).count();
		long online = all.stream().filter(u -> isOnline(u, now)).count();
		return new PresenceSummaryDto(all.size(), active, online);
	}

	@Transactional(readOnly = true)
	public UserDto me() {
		String userId = AuthContext.requireUserId();
		UserEntity user = userRepository.findById(userId)
				.orElseThrow(() -> new UnauthorizedException("Account not found."));
		return toDto(user);
	}

	public String encodePassword(String rawPassword) {
		return passwordEncoder.encode(rawPassword);
	}

	private UserDto toDto(UserEntity u) {
		return new UserDto(
				u.getId(),
				u.getUsername(),
				u.getDisplayName(),
				ownerPolicy.isOwner(u.getUsername()),
				u.getCreatedAt()
		);
	}
}
