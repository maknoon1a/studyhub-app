package com.studyhub.repository;

import com.studyhub.model.MediaAssetEntity;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MediaAssetRepository extends JpaRepository<MediaAssetEntity, String> {
	Optional<MediaAssetEntity> findFirstByName(String name);

	Optional<MediaAssetEntity> findByOwnerUserIdAndName(String ownerUserId, String name);

	Optional<MediaAssetEntity> findByOwnerUserIdIsNullAndName(String name);

	List<MediaAssetEntity> findByOwnerUserIdIsNullOrOwnerUserId(String ownerUserId);

	List<MediaAssetEntity> findByOwnerUserId(String ownerUserId);

	void deleteByOwnerUserId(String ownerUserId);
}
