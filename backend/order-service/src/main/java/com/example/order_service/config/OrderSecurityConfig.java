package com.example.order_service.config;

import java.util.Base64;
import java.util.Collection;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestClient;

@Configuration
public class OrderSecurityConfig {
  @Bean RestClient.Builder orderRestClientBuilder() { return RestClient.builder(); }
  @Bean SecretKey orderJwtKey(@Value("${security.jwt.secret-base64}") String value) {
    byte[] secret = Base64.getDecoder().decode(value);
    if (secret.length < 32) throw new IllegalStateException("JWT key must contain at least 256 bits.");
    return new SecretKeySpec(secret, "HmacSHA256");
  }
  @Bean JwtDecoder orderJwtDecoder(SecretKey orderJwtKey) {
    return NimbusJwtDecoder.withSecretKey(orderJwtKey).macAlgorithm(MacAlgorithm.HS256).build();
  }
  @Bean JwtAuthenticationConverter orderJwtConverter() {
    var converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(jwt -> {
      Object claim = jwt.getClaims().get("authorities");
      if (!(claim instanceof Collection<?> values)) return List.of();
      return values.stream().filter(String.class::isInstance).map(String.class::cast)
        .map(SimpleGrantedAuthority::new).map(GrantedAuthority.class::cast).toList();
    });
    return converter;
  }
  @Bean SecurityFilterChain orderSecurity(HttpSecurity http, JwtAuthenticationConverter orderJwtConverter) throws Exception {
    return http.csrf(AbstractHttpConfigurer::disable)
      .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(a -> a.requestMatchers("/actuator/health").permitAll()
        .requestMatchers("/api/v1/cart", "/api/v1/cart/**").hasAuthority("ROLE_CUSTOMER")
        // Seller order operations have their own ownership and permission checks in
        // OrderQueryService and OrderOperationsService. Keep them ahead of the
        // customer-only /orders/** matcher below.
        .requestMatchers("/api/v1/orders/operations", "/api/v1/orders/operations/**")
          .hasAnyAuthority("ROLE_ADMIN", "ROLE_SELLER")
        // The history controller checks whether the caller owns the order or is
        // an admin/seller with access to one of its items.
        .requestMatchers("/api/v1/orders/*/status-history")
          .hasAnyAuthority("ROLE_CUSTOMER", "ROLE_ADMIN", "ROLE_SELLER")
        .requestMatchers("/api/v1/orders/**").hasAuthority("ROLE_CUSTOMER").anyRequest().authenticated())
      .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(orderJwtConverter)))
      .build();
  }
}
