package com.studyhub.repository;

import com.studyhub.model.QuizAttemptEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuizAttemptRepository extends JpaRepository<QuizAttemptEntity, String> {
	List<QuizAttemptEntity> findByOwnerUserIdOrderByUpdatedAtDesc(String ownerUserId);

	List<QuizAttemptEntity> findByOwnerUserIdAndPackageIdOrderByStartedAtDesc(String ownerUserId, String packageId);

	List<QuizAttemptEntity> findByOwnerUserIdAndCourseIgnoreCase(String ownerUserId, String course);

	Optional<QuizAttemptEntity> findByIdAndOwnerUserId(String id, String ownerUserId);

	void deleteByOwnerUserIdAndPackageId(String ownerUserId, String packageId);

	void deleteByOwnerUserId(String ownerUserId);
}
