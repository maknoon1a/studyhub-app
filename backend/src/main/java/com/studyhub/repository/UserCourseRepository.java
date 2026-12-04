package com.studyhub.repository;

import com.studyhub.model.UserCourseEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserCourseRepository extends JpaRepository<UserCourseEntity, String> {
	List<UserCourseEntity> findByOwnerUserIdOrderBySortOrderAscCreatedAtAsc(String ownerUserId);

	Optional<UserCourseEntity> findByIdAndOwnerUserId(String id, String ownerUserId);

	Optional<UserCourseEntity> findByOwnerUserIdAndCodeIgnoreCase(String ownerUserId, String code);

	boolean existsByOwnerUserIdAndCodeIgnoreCase(String ownerUserId, String code);

	boolean existsByOwnerUserIdAndSlugIgnoreCase(String ownerUserId, String slug);

	void deleteByOwnerUserId(String ownerUserId);
}
