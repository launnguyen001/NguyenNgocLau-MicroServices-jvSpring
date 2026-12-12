package com.example.user_service.service;

import com.example.user_service.dto.AuthDtos;
import com.example.user_service.entity.UserCredentialEntity;
import com.example.user_service.entity.UserEntity;
import com.example.user_service.enums.AccountStatus;
import com.example.user_service.exception.AuthenticationException;
import com.example.user_service.repository.UserCredentialRepository;
import com.example.user_service.repository.UserRepository;
import com.example.user_service.repository.SellerMembershipRepository;
import com.example.user_service.enums.MembershipStatus;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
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

  public AuthService(
    UserRepository users,
    SellerMembershipRepository sellerMemberships,
    UserCredentialRepository credentials,
    JdbcTemplate jdbc,
    PasswordEncoder passwordEncoder,
    JwtEncoder jwtEncoder,
    @Value("${security.jwt.access-token-ttl-seconds:900}") long tokenTtlSeconds
  ) {
    this.users = users;
    this.sellerMemberships = sellerMemberships;
    this.credentials = credentials;
    this.jdbc = jdbc;
    this.passwordEncoder = passwordEncoder;
    this.jwtEncoder = jwtEncoder;
    this.tokenTtlSeconds = tokenTtlSeconds;
  }

  @Transactional(readOnly = true)
  public AuthDtos.TokenResponse login(AuthDtos.LoginRequest request) {
    UserEntity user = users
      .findByEmailIgnoreCase(request.email().trim())
      .orElseThrow(() ->
        new AuthenticationException("Invalid email or password.")
      );
    if (user.getAccountStatus() != AccountStatus.ACTIVE) {
      throw new AuthenticationException("Account is not active.");
    }

    UserCredentialEntity credential = credentials
      .findById(user.getId())
      .orElseThrow(() ->
        new AuthenticationException("Invalid email or password.")
      );
    if (
      !passwordEncoder.matches(request.password(), credential.getPasswordHash())
    ) {
      throw new AuthenticationException("Invalid email or password.");
    }

    List<String> roles = jdbc.queryForList(
      "SELECT r.role_code FROM user_roles ur JOIN roles r ON r.id = ur.role_id WHERE ur.user_id = ?",
      String.class,
      user.getId()
    );
    Set<String> authorities = new LinkedHashSet<>();
    roles.forEach(role -> authorities.add("ROLE_" + role));
    authorities.addAll(
      jdbc.queryForList(
        """
        SELECT DISTINCT p.permission_code
        FROM user_roles ur
        JOIN role_permissions rp ON rp.role_id = ur.role_id
        JOIN permissions p ON p.id = rp.permission_id
        WHERE ur.user_id = ?
        """,
        String.class,
        user.getId()
      )
    );
    List<String> sellerIds = sellerMemberships.findAllByUser_Id(user.getId())
      .stream()
      .filter(membership -> membership.getMembershipStatus() == MembershipStatus.ACTIVE)
      .map(membership -> membership.getId().getSellerId().toString())
      .toList();

    Instant now = Instant.now();
    JwtClaimsSet claims = JwtClaimsSet.builder()
      .issuer("user-service")
      .issuedAt(now)
      .expiresAt(now.plusSeconds(tokenTtlSeconds))
      .subject(user.getId().toString())
      .claim("user_id", user.getId().toString())
      .claim("email", user.getEmail())
      .claim("roles", roles)
      .claim("authorities", authorities)
      .claim("seller_ids", sellerIds)
      .build();

    String token = jwtEncoder
      .encode(
        JwtEncoderParameters.from(
          JwsHeader.with(MacAlgorithm.HS256).build(),
          claims
        )
      )
      .getTokenValue();
    return new AuthDtos.TokenResponse(token, "Bearer", tokenTtlSeconds);
  }
}
