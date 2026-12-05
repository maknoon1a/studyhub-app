package com.studyhub.service;

import com.studyhub.auth.AuthContext;
import com.studyhub.auth.OwnerPolicy;
import com.studyhub.common.JsonCodec;
import com.studyhub.common.ResourceNotFoundException;
import com.studyhub.dto.AdminUserDtos.AdminUserAttemptItemDto;
import com.studyhub.dto.AdminUserDtos.AdminUserCardDto;
import com.studyhub.dto.AdminUserDtos.AdminUserCourseItemDto;
import com.studyhub.dto.AdminUserDtos.AdminUserDetailDto;
import com.studyhub.dto.AdminUserDtos.AdminUsersOverviewDto;
import com.studyhub.model.PracticePackageEntity;
import com.studyhub.model.QuizAttemptEntity;
import com.studyhub.model.UserCourseEntity;
import com.studyhub.model.UserEntity;
import com.studyhub.repository.AppPreferenceRepository;
import com.studyhub.repository.MediaAssetRepository;
import com.studyhub.repository.PracticePackageRepository;
import com.studyhub.repository.QuizAttemptRepository;
import com.studyhub.repository.UserCourseRepository;
import com.studyhub.repository.UserRepository;
import java.time.Instant;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.JsonNode;

@Slf4j
@Service
@RequiredArgsConstructor
public class AdminUserService {

	private final UserRepository userRepository;
	private final UserCourseRepository courseRepository;
	private final PracticePackageRepository packageRepository;
	private final QuizAttemptRepository attemptRepository;
	private final AppPreferenceRepository preferenceRepository;
	private final MediaAssetRepository mediaAssetRepository;
	private final AuthService authService;
	private final BackupService backupService;
	private final OwnerPolicy ownerPolicy;
	private final JsonCodec jsonCodec;

	@Transactional(readOnly = true)
	public AdminUsersOverviewDto listUsers() {
		ownerPolicy.requireOwner();
		Instant now = Instant.now();
		List<UserEntity> all = userRepository.findAllByOrderByCreatedAtAsc();
		List<AdminUserCardDto> cards = all.stream()
				.map(u -> new AdminUserCardDto(
						u.getId(),
						u.getUsername(),
						u.getDisplayName(),
						ownerPolicy.isOwner(u.getUsername()),
						u.isActive(),
						AuthService.isOnline(u, now),
						u.getLastSeenAt(),
						u.getCreatedAt()
				))
				.toList();

		long online = cards.stream().filter(AdminUserCardDto::online).count();
		long active = cards.stream().filter(AdminUserCardDto::active).count();
		long inactive = cards.size() - active;
		return new AdminUsersOverviewDto(cards.size(), online, active, inactive, cards);
	}

	@Transactional(readOnly = true)
	public AdminUserDetailDto getUserDetail(String userId) {
		ownerPolicy.requireOwner();
		UserEntity user = userRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found."));
		Instant now = Instant.now();

		List<UserCourseEntity> courses = courseRepository.findByOwnerUserIdOrderBySortOrderAscCreatedAtAsc(userId);
		List<PracticePackageEntity> packages = packageRepository.findByOwnerUserIdOrderByCourseAscSectionAscCreatedAtAsc(userId);
		List<QuizAttemptEntity> attempts = attemptRepository.findByOwnerUserIdOrderByUpdatedAtDesc(userId);

		Map<String, Integer> pkgCountByCourse = new HashMap<>();
		Map<String, String> pkgTitleById = new HashMap<>();
		for (PracticePackageEntity p : packages) {
			pkgCountByCourse.merge(p.getCourse().toUpperCase(Locale.ROOT), 1, Integer::sum);
			pkgTitleById.put(p.getId(), p.getTitle());
		}

		List<AdminUserCourseItemDto> courseItems = courses.stream()
				.map(c -> {
					JsonNode secs = jsonCodec.readTree(c.getSectionsJson());
					int secCount = secs.isArray() ? secs.size() : 0;
					return new AdminUserCourseItemDto(
							c.getId(),
							c.getCode(),
							c.getName(),
							c.isActive(),
							secCount,
							pkgCountByCourse.getOrDefault(c.getCode().toUpperCase(Locale.ROOT), 0)
					);
				})
				.toList();

		int completed = 0;
		int inProgress = 0;
		double pctSum = 0;
		int pctCount = 0;

		List<AdminUserAttemptItemDto> attemptItems = attempts.stream()
				.map(a -> {
					Double pct = (a.getScoreEarned() != null && a.getScoreMax() != null && a.getScoreMax() > 0)
							? Math.round((a.getScoreEarned() / a.getScoreMax()) * 1000.0) / 10.0
							: null;
					return new AdminUserAttemptItemDto(
							a.getId(),
							a.getPackageId(),
							pkgTitleById.getOrDefault(a.getPackageId(), a.getPackageId()),
							a.getCourse(),
							a.getSection(),
							a.getStatus(),
							a.getScoreEarned(),
							a.getScoreMax(),
							pct,
							a.getElapsedSeconds(),
							a.getUpdatedAt(),
							a.getSubmittedAt()
					);
				})
				.toList();

		for (AdminUserAttemptItemDto a : attemptItems) {
			if ("SUBMITTED".equals(a.status())) {
				completed++;
				if (a.scorePercent() != null) {
					pctSum += a.scorePercent();
					pctCount++;
				}
			} else if ("IN_PROGRESS".equals(a.status())) {
				inProgress++;
			}
		}

		Double avgPct = pctCount > 0 ? Math.round((pctSum / pctCount) * 10.0) / 10.0 : null;

		return new AdminUserDetailDto(
				user.getId(),
				user.getUsername(),
				user.getDisplayName(),
				ownerPolicy.isOwner(user.getUsername()),
				user.isActive(),
				AuthService.isOnline(user, now),
				user.getLastSeenAt(),
				user.getCreatedAt(),
				courses.size(),
				packages.size(),
				completed,
				inProgress,
				avgPct,
				courseItems,
				attemptItems
		);
	}

	@Transactional
	public AdminUserCardDto setUserActive(String userId, boolean active) {
		ownerPolicy.requireOwner();
		UserEntity user = userRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found."));
		if (!active && ownerPolicy.isOwner(user.getUsername())) {
			throw new IllegalArgumentException("The owner account cannot be deactivated.");
		}
		user.setActive(active);
		if (!active) {
			user.setLoggedOut(true);
		}
		user = userRepository.save(user);
		Instant now = Instant.now();
		return new AdminUserCardDto(
				user.getId(),
				user.getUsername(),
				user.getDisplayName(),
				ownerPolicy.isOwner(user.getUsername()),
				user.isActive(),
				AuthService.isOnline(user, now),
				user.getLastSeenAt(),
				user.getCreatedAt()
		);
	}

	@Transactional
	public void updateUserPassword(String userId, String newPassword) {
		ownerPolicy.requireOwner();
		if (newPassword == null || newPassword.length() < 6) {
			throw new IllegalArgumentException("New password must be at least 6 characters.");
		}
		UserEntity user = userRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found."));
		user.setPasswordHash(authService.encodePassword(newPassword));
		userRepository.save(user);
	}

	@Transactional(readOnly = true)
	public Map<String, Object> exportUserBackup(String userId) {
		ownerPolicy.requireOwner();
		if (!userRepository.existsById(userId)) {
			throw new ResourceNotFoundException("User not found.");
		}
		return backupService.exportBackupForUser(userId);
	}

	@Transactional
	public void deleteUser(String userId) {
		ownerPolicy.requireOwner();
		UserEntity user = userRepository.findById(userId)
				.orElseThrow(() -> new ResourceNotFoundException("User not found."));
		if (ownerPolicy.isOwner(user.getUsername()) || user.getId().equals(AuthContext.requireUserId())) {
			throw new IllegalArgumentException("The owner account cannot be deleted.");
		}
		attemptRepository.deleteByOwnerUserId(userId);
		packageRepository.deleteByOwnerUserId(userId);
		courseRepository.deleteByOwnerUserId(userId);
		preferenceRepository.deleteByOwnerUserId(userId);
		mediaAssetRepository.deleteByOwnerUserId(userId);
		userRepository.delete(user);
		log.info("Owner permanently deleted user account: @{} ({})", user.getUsername(), userId);
	}
}
