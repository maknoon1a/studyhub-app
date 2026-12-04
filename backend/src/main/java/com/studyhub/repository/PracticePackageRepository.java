package com.studyhub.repository;

import com.studyhub.model.PracticePackageEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface PracticePackageRepository extends JpaRepository<PracticePackageEntity, String> {
	List<PracticePackageEntity> findByOwnerUserIdAndCourseIgnoreCaseAndSectionIgnoreCaseOrderByCreatedAtAsc(
			String ownerUserId, String course, String section);

	List<PracticePackageEntity> findByOwnerUserIdAndCourseIgnoreCaseOrderByCreatedAtAsc(
			String ownerUserId, String course);

	List<PracticePackageEntity> findByOwnerUserIdOrderByCourseAscSectionAscCreatedAtAsc(String ownerUserId);

	Optional<PracticePackageEntity> findByIdAndOwnerUserId(String id, String ownerUserId);

	void deleteByOwnerUserId(String ownerUserId);
}
