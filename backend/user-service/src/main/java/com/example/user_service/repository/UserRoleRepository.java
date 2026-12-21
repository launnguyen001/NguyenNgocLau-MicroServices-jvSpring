package com.example.user_service.repository;

import com.example.user_service.entity.UserRoleEntity;
import com.example.user_service.entity.UserRoleId;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface UserRoleRepository
  extends JpaRepository<UserRoleEntity, UserRoleId> {
  List<UserRoleEntity> findAllByUser_Id(UUID userId);
}
