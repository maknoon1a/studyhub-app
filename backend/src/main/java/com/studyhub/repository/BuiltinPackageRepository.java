package com.studyhub.repository;

import com.studyhub.model.BuiltinPackageEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BuiltinPackageRepository extends JpaRepository<BuiltinPackageEntity, String> {
	List<BuiltinPackageEntity> findByCourseIgnoreCaseOrderBySectionAscIdAsc(String course);

	List<BuiltinPackageEntity> findAllByOrderByCourseAscSectionAscIdAsc();
}
