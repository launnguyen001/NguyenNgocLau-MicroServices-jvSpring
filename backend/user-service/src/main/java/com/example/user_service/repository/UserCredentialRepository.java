package com.example.user_service.repository;

import com.example.user_service.entity.UserCredentialEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserCredentialRepository extends JpaRepository<UserCredentialEntity, UUID> {
  Optional<UserCredentialEntity> findByUserId(UUID userId);
}
