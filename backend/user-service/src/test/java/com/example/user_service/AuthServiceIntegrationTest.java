package com.example.user_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.user_service.dto.AuthDtos;
import com.example.user_service.exception.AuthenticationException;
import com.example.user_service.repository.UserCredentialRepository;
import com.example.user_service.repository.UserRepository;
import com.example.user_service.service.AuthService;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
  webEnvironment = SpringBootTest.WebEnvironment.MOCK,
  properties = {
    "JWT_SECRET_BASE64=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
    "USER_PAYOUT_ENCRYPTION_KEY_BASE64=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
    "USER_PAYOUT_ENCRYPTION_KEY_VERSION=auth-integration-test"
  }
)
@Transactional
class AuthServiceIntegrationTest {
  @Autowired private AuthService auth;
  @Autowired private UserRepository users;
  @Autowired private UserCredentialRepository credentials;
  @Autowired private PasswordEncoder passwordEncoder;

  @Test
  void registerLoginByEmailAndPhoneAndChangePassword() {
    String email = "auth-" + UUID.randomUUID() + "@example.test";
    String phone = "+849" + String.format("%08d", ThreadLocalRandom.current().nextInt(100000000));
    String initialPassword = "InitialPass#123";
    var registration = auth.register(new AuthDtos.RegisterRequest(
      email, phone, "Auth Integration User", initialPassword
    ));

    assertThat(registration.accessToken()).isNotBlank();
    var user = users.findByEmailIgnoreCase(email).orElseThrow();
    var credential = credentials.findById(user.getId()).orElseThrow();
    assertThat(credential.getPasswordHash()).isNotEqualTo(initialPassword);
    assertThat(passwordEncoder.matches(initialPassword, credential.getPasswordHash())).isTrue();

    assertThat(auth.login(new AuthDtos.LoginRequest(email, null, initialPassword)).accessToken()).isNotBlank();
    assertThat(auth.login(new AuthDtos.LoginRequest(null, phone, initialPassword)).accessToken()).isNotBlank();

    auth.changePassword(user.getId(), new AuthDtos.ChangePasswordRequest(
      initialPassword, "ChangedPassword#456"
    ));
    assertThat(auth.login(new AuthDtos.LoginRequest(email, null, "ChangedPassword#456")).accessToken()).isNotBlank();
    assertThatThrownBy(() -> auth.login(new AuthDtos.LoginRequest(email, null, initialPassword)))
      .isInstanceOf(AuthenticationException.class);
  }
}
