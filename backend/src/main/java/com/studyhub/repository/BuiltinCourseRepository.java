package com.studyhub.repository;

import com.studyhub.model.BuiltinCourseEntity;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface BuiltinCourseRepository extends JpaRepository<BuiltinCourseEntity, String> {
	List<BuiltinCourseEntity> findAllByOrderBySortOrderAscCodeAsc();
}
