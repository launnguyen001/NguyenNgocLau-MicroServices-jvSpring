package com.example.user_service.service;

import com.example.user_service.event.outbox.UserDomainEventOutbox;

import com.example.user_service.dto.AuthDtos;
import com.example.user_service.entity.UserCredentialEntity;
import com.example.user_service.entity.UserEntity;
import com.example.user_service.entity.UserProfileEntity;
import com.example.user_service.enums.AccountStatus;
import com.example.user_service.enums.MembershipStatus;
import com.example.user_service.enums.SellerAccountStatus;
import com.example.user_service.exception.AuthenticationException;
import com.example.user_service.exception.ConflictException;
import com.example.user_service.repository.UserCredentialRepository;
import com.example.user_service.repository.UserRepository;
import com.example.user_service.repository.SellerMembershipRepository;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuthService {
  private final UserRepository users;
  private final SellerMembershipRepository sellerMemberships;
  private final UserCredentialRepository credentials;
  private final JdbcTemplate jdbc;
  private final PasswordEncoder passwordEncoder;
  private final JwtEncoder jwtEncoder;
  private final long tokenTtlSeconds;
  private final UserDomainEventOutbox eventOutbox;

  public AuthService(UserRepository users, SellerMembershipRepository sellerMemberships,
      UserCredentialRepository credentials, JdbcTemplate jdbc, PasswordEncoder passwordEncoder,
      JwtEncoder jwtEncoder, @Value("${security.jwt.access-token-ttl-seconds:900}") long tokenTtlSeconds,
      UserDomainEventOutbox eventOutbox) {
    this.users = users;
    this.sellerMemberships = sellerMemberships;
    this.credentials = credentials;
    this.jdbc = jdbc;
    this.passwordEncoder = passwordEncoder;
    this.jwtEncoder = jwtEncoder;
    this.tokenTtlSeconds = tokenTtlSeconds;
    this.eventOutbox = eventOutbox;
  }

  @Transactional
  public AuthDtos.TokenResponse register(AuthDtos.RegisterRequest request) {
    String email = normalize(request.email());
    String phone = normalize(request.phoneE164());
    if (email == null && phone == null) throw new ConflictException("Email or phone is required.");
    if (email != null && users.existsByEmailIgnoreCase(email)) throw new ConflictException("Email already exists.");
    if (phone != null && users.existsByPhoneE164(phone)) throw new ConflictException("Phone already exists.");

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
    user = users.saveAndFlush(user);

    UUID customerRoleId = jdbc.queryForObject("SELECT id FROM roles WHERE role_code = 'CUSTOMER'", UUID.class);
    jdbc.update("INSERT INTO user_roles (user_id, role_id) VALUES (?, ?)", user.getId(), customerRoleId);
    eventOutbox.enqueue("user.registered.v1", "USER", user.getId(),
      Map.of("userId", user.getId(), "displayName", request.displayName().trim()),
      Map.of("type", "USER", "userId", user.getId()));
    return issueToken(user);
  }

  @Transactional(readOnly = true)
  public AuthDtos.TokenResponse login(AuthDtos.LoginRequest request) {
    UserEntity user = null;
    if (request.email() != null && !request.email().isBlank()) {
      user = users.findByEmailIgnoreCase(request.email().trim()).orElse(null);
    } else if (request.phoneE164() != null && !request.phoneE164().isBlank()) {
      user = users.findByPhoneE164(request.phoneE164().trim()).orElse(null);
    }
    if (user == null) throw new AuthenticationException("Invalid credentials.");
    if (user.getAccountStatus() != AccountStatus.ACTIVE) throw new AuthenticationException("Account is not active.");
    UserCredentialEntity credential = credentials.findById(user.getId())
      .orElseThrow(() -> new AuthenticationException("Invalid credentials."));
    if (!passwordEncoder.matches(request.password(), credential.getPasswordHash()))
      throw new AuthenticationException("Invalid credentials.");
    return issueToken(user);
  }

  @Transactional(readOnly = true)
  public AuthDtos.TokenResponse refresh(UUID userId) {
    UserEntity user = users.findById(userId)
      .orElseThrow(() -> new AuthenticationException("Invalid account."));
    if (user.getAccountStatus() != AccountStatus.ACTIVE)
      throw new AuthenticationException("Account is not active.");
    return issueToken(user);
  }

  @Transactional
  public void changePassword(UUID userId, AuthDtos.ChangePasswordRequest request) {
    UserEntity user = users.findById(userId)
      .orElseThrow(() -> new AuthenticationException("Invalid credentials."));
    if (user.getAccountStatus() != AccountStatus.ACTIVE)
      throw new AuthenticationException("Account is not active.");
    UserCredentialEntity credential = credentials.findById(userId)
      .orElseThrow(() -> new AuthenticationException("Password credential not found."));
    if (!passwordEncoder.matches(request.currentPassword(), credential.getPasswordHash()))
      throw new AuthenticationException("Current password is incorrect.");
    if (passwordEncoder.matches(request.newPassword(), credential.getPasswordHash()))
      throw new ConflictException("New password must differ from current password.");
    credential.setPasswordHash(passwordEncoder.encode(request.newPassword()));
    credential.setPasswordChangedAt(Instant.now());
    credential.setPasswordResetRequired(false);
    credentials.save(credential);
    eventOutbox.enqueue("user.password.changed.v1", "USER", userId,
      Map.of("userId", userId), Map.of("type", "USER", "userId", userId));
  }

  private AuthDtos.TokenResponse issueToken(UserEntity user) {
    List<String> roles = jdbc.queryForList(
      "SELECT r.role_code FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = ?",
      String.class, user.getId());
    Set<String> authorities = new LinkedHashSet<>();
    roles.forEach(role -> authorities.add("ROLE_" + role));
    authorities.addAll(jdbc.queryForList("""
      SELECT DISTINCT p.permission_code
      FROM user_roles ur
      JOIN role_permissions rp ON rp.role_id = ur.role_id
      JOIN permissions p ON p.id = rp.permission_id
      WHERE ur.user_id = ?
      """, String.class, user.getId()));
    List<String> sellerIds = sellerMemberships.findAllByUser_Id(user.getId()).stream()
      .filter(m -> m.getMembershipStatus() == MembershipStatus.ACTIVE)
      .filter(m -> m.getSellerProfile().getAccountStatus() != SellerAccountStatus.SUSPENDED
        && m.getSellerProfile().getAccountStatus() != SellerAccountStatus.CLOSED)
      .map(m -> m.getId().getSellerId().toString()).toList();
    Instant now = Instant.now();
    JwtClaimsSet claims = JwtClaimsSet.builder().issuer("user-service")
      .issuedAt(now).expiresAt(now.plusSeconds(tokenTtlSeconds))
      .subject(user.getId().toString()).claim("user_id", user.getId().toString())
      .claim("email", user.getEmail()).claim("roles", roles)
      .claim("authorities", authorities).claim("seller_ids", sellerIds).build();
    String token = jwtEncoder.encode(JwtEncoderParameters.from(
      JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    return new AuthDtos.TokenResponse(token, "Bearer", tokenTtlSeconds);
  }

  private String normalize(String value) {
    return value == null || value.isBlank() ? null : value.trim().toLowerCase();
  }
}
