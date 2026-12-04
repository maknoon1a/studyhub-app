package com.studyhub.repository;

import com.studyhub.model.AppPreferenceEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AppPreferenceRepository extends JpaRepository<AppPreferenceEntity, String> {
	List<AppPreferenceEntity> findByOwnerUserId(String ownerUserId);

	Optional<AppPreferenceEntity> findByOwnerUserIdAndPrefKey(String ownerUserId, String prefKey);

	void deleteByOwnerUserId(String ownerUserId);
}
