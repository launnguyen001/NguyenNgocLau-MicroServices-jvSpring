package com.example.user_service.config;

import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

@Component
public class DemoCredentialSeeder implements ApplicationRunner {

  private record DemoAccount(UUID userId, String password) {}

  private final JdbcTemplate jdbc;
  private final PasswordEncoder passwordEncoder;
  private final List<DemoAccount> accounts;

  public DemoCredentialSeeder(
    JdbcTemplate jdbc,
    PasswordEncoder passwordEncoder,
    @Value("${DEMO_ADMIN_PASSWORD:}") String adminPassword,
    @Value("${DEMO_CUSTOMER_PASSWORD:}") String customerPassword,
    @Value("${DEMO_SELLER_PASSWORD:}") String sellerPassword
  ) {
    this.jdbc = jdbc;
    this.passwordEncoder = passwordEncoder;
    this.accounts = List.of(
      new DemoAccount(
        UUID.fromString("30000000-0000-4000-8000-000000000001"),
        adminPassword
      ),
      new DemoAccount(
        UUID.fromString("30000000-0000-4000-8000-000000000002"),
        customerPassword
      ),
      new DemoAccount(
        UUID.fromString("30000000-0000-4000-8000-000000000003"),
        sellerPassword
      )
    );
  }

  @Override
  public void run(ApplicationArguments args) {
    for (DemoAccount account : accounts) {
      if (account.password() == null || account.password().isBlank()) {
        continue;
      }
      jdbc.update(
        """
        INSERT INTO user_credentials
            (user_id, password_hash, password_changed_at, password_reset_required)
        VALUES (?, ?, now(), FALSE)
        ON CONFLICT (user_id) DO NOTHING
        """,
        account.userId(),
        passwordEncoder.encode(account.password())
      );
    }
  }
}
