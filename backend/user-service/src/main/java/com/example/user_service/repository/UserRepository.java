package com.example.user_service.repository;

import com.example.user_service.entity.UserEntity;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface UserRepository extends JpaRepository<UserEntity, UUID> {
  @Query("select u from UserEntity u where lower(u.email) = lower(:email)")
  Optional<UserEntity> findByEmailIgnoreCase(@Param("email") String email);

  Optional<UserEntity> findByPhoneE164(String phoneE164);

  boolean existsByPhoneE164(String phoneE164);

  @Query(
      "select case when count(u)>0 then true else false end from UserEntity u where"
          + " lower(u.email)=lower(:email)")
  boolean existsByEmailIgnoreCase(@Param("email") String email);
}
