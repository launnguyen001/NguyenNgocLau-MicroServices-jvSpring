package com.example.user_service.service;

import com.example.user_service.dto.*;
import com.example.user_service.entity.*;
import com.example.user_service.enums.AccountStatus;
import com.example.user_service.exception.ConflictException;
import com.example.user_service.mapper.UserMapper;
import com.example.user_service.repository.RoleRepository;
import com.example.user_service.repository.UserRepository;
import com.example.user_service.repository.UserCredentialRepository;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
  private final UserRepository users;
  private final UserCredentialRepository credentials;
  private final RoleRepository roles;
  private final PasswordEncoder passwordEncoder;
  private final JwtService jwtService;
  private final UserMapper userMapper;

  public AuthService(
      UserRepository users,
      UserCredentialRepository credentials,
      RoleRepository roles,
      PasswordEncoder passwordEncoder,
      JwtService jwtService,
      UserMapper userMapper) {
    this.users = users;
    this.credentials = credentials;
    this.roles = roles;
    this.passwordEncoder = passwordEncoder;
    this.jwtService = jwtService;
    this.userMapper = userMapper;
  }

  @Transactional
  public AuthResponse register(RegisterRequest request) {
    String email = request.email().trim().toLowerCase(Locale.ROOT);
    String phone = request.phoneE164() == null || request.phoneE164().isBlank()
        ? null : request.phoneE164().trim();
    if (users.existsByEmailIgnoreCase(email)) {
      throw new ConflictException("Email already exists.");
    }
    if (phone != null && users.existsByPhoneE164(phone)) {
      throw new ConflictException("Phone already exists.");
    }

    UserEntity user = new UserEntity();
    user.setEmail(email);
    user.setPhoneE164(phone);

    UserProfileEntity profile = new UserProfileEntity();
    profile.setUser(user);
    profile.setDisplayName(request.displayName().trim());
    user.setProfile(profile);

    UserCredentialEntity credential = new UserCredentialEntity();
    credential.setUser(user);
    credential.setPasswordHash(passwordEncoder.encode(request.password()));
    user.setCredential(credential);

    RoleEntity customerRole = roles.findByRoleCode("CUSTOMER")
        .orElseThrow(() -> new IllegalStateException("Required CUSTOMER role is missing."));
    UserRoleEntity userRole = new UserRoleEntity();
    userRole.setId(new UserRoleId(null, customerRole.getId()));
    userRole.setUser(user);
    userRole.setRole(customerRole);
    userRole.setAssignedAt(Instant.now());
    user.getUserRoles().add(userRole);

    UserEntity saved = users.save(user);
    return createAuthResponse(saved, List.of("CUSTOMER"));
  }

  @Transactional(readOnly = true)
  public AuthResponse login(LoginRequest request) {
    String identifier = request.identifier().trim();
    UserEntity user = users.findByEmailIgnoreCase(identifier)
        .or(() -> users.findByPhoneE164(identifier))
        .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));

    if (user.getAccountStatus() != AccountStatus.ACTIVE) {
      throw new BadCredentialsException("Account is not active.");
    }

    UserCredentialEntity credential = credentials.findByUserId(user.getId())
        .orElseThrow(() -> new BadCredentialsException("Invalid credentials."));
    if (!passwordEncoder.matches(request.password(), credential.getPasswordHash())) {
      throw new BadCredentialsException("Invalid credentials.");
    }

    List<String> roleCodes = user.getUserRoles().stream()
        .map(UserRoleEntity::getRole)
        .map(RoleEntity::getRoleCode)
        .toList();
    return createAuthResponse(user, roleCodes);
  }

  private AuthResponse createAuthResponse(UserEntity user, List<String> roles) {
    String token = jwtService.issue(user.getId(), user.getEmail(), roles);
    return new AuthResponse("Bearer", token, jwtService.expiresAt(), userMapper.toResponse(user));
  }
}
