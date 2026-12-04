package com.studyhub.repository;

import com.studyhub.model.UserEntity;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRepository extends JpaRepository<UserEntity, String> {
	Optional<UserEntity> findByUsernameIgnoreCase(String username);

	boolean existsByUsernameIgnoreCase(String username);
}
