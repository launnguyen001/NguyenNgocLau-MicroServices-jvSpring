package com.example.user_service.service;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import java.time.Instant;
import java.util.Date;
import java.util.List;
import java.util.UUID;
import javax.crypto.SecretKey;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class JwtService {
  private final SecretKey key;
  private final long expirationSeconds;

  public JwtService(
      @Value("${USER_JWT_SECRET_BASE64}") String secret,
      @Value("${USER_JWT_EXPIRATION_SECONDS:3600}") long expirationSeconds) {
    byte[] decoded = Decoders.BASE64.decode(secret);
    if (decoded.length < 32) {
      throw new IllegalArgumentException("USER_JWT_SECRET_BASE64 must decode to at least 32 bytes.");
    }
    this.key = Keys.hmacShaKeyFor(decoded);
    this.expirationSeconds = expirationSeconds;
  }

  public String issue(UUID userId, String email, List<String> roles) {
    Instant now = Instant.now();
    return Jwts.builder()
        .subject(userId.toString())
        .claim("email", email)
        .claim("roles", roles)
        .issuedAt(Date.from(now))
        .expiration(Date.from(now.plusSeconds(expirationSeconds)))
        .signWith(key)
        .compact();
  }

  public Claims parse(String token) {
    return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
  }

  public Instant expiresAt() {
    return Instant.now().plusSeconds(expirationSeconds);
  }
}
