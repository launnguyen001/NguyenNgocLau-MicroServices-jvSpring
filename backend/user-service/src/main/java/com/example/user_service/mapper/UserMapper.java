package com.example.user_service.mapper;

import com.example.user_service.dto.*;
import com.example.user_service.entity.*;
import org.springframework.stereotype.Component;

@Component
public class UserMapper {
  public UserResponse toResponse(UserEntity e) {
    UserProfileEntity p = e.getProfile();
    return new UserResponse(
        e.getId(),
        e.getEmail(),
        e.getPhoneE164(),
        e.getAccountStatus(),
        p == null ? null : p.getDisplayName(),
        p == null ? null : p.getAvatarUrl(),
        e.getCreatedAt(),
        e.getUpdatedAt());
  }

  public void apply(UserEntity e, UserUpdateRequest r) {
    e.setEmail(r.email() == null ? null : r.email().trim().toLowerCase());
    e.setPhoneE164(r.phoneE164());
    if (r.accountStatus() != null) e.setAccountStatus(r.accountStatus());
  }

  public void applyProfile(UserEntity u, UserProfileRequest r) {
    UserProfileEntity p = u.getProfile();
    if (p == null) {
      p = new UserProfileEntity();
      p.setUser(u);
      u.setProfile(p);
    }
    p.setDisplayName(r.displayName().trim());
    p.setAvatarUrl(r.avatarUrl());
  }
}
