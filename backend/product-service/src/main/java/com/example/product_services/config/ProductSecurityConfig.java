package com.example.product_services.config;

import java.util.Base64;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
public class ProductSecurityConfig {

  @Bean
  SecretKey jwtSecretKey(@Value("${security.jwt.secret-base64}") String secretBase64) {
    byte[] secret = Base64.getDecoder().decode(secretBase64);
    if (secret.length < 32) throw new IllegalStateException("JWT secret must contain at least 256 bits.");
    return new SecretKeySpec(secret, "HmacSHA256");
  }

  @Bean
  JwtDecoder jwtDecoder(SecretKey jwtSecretKey) {
    return NimbusJwtDecoder.withSecretKey(jwtSecretKey).macAlgorithm(MacAlgorithm.HS256).build();
  }

  @Bean
  JwtAuthenticationConverter jwtAuthenticationConverter() {
    JwtAuthenticationConverter converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(this::authoritiesFrom);
    return converter;
  }

  private java.util.Collection<GrantedAuthority> authoritiesFrom(Jwt jwt) {
    Object claim = jwt.getClaims().get("authorities");
    if (!(claim instanceof java.util.Collection<?> values)) return java.util.List.of();
    return values.stream().filter(String.class::isInstance).map(String.class::cast)
      .map(value -> (GrantedAuthority) new SimpleGrantedAuthority(value)).toList();
  }

  @Bean
  SecurityFilterChain securityFilterChain(HttpSecurity http, JwtAuthenticationConverter converter) throws Exception {
    return http.csrf(AbstractHttpConfigurer::disable)
      .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(auth -> auth
        .requestMatchers("/actuator/health").permitAll()
        .requestMatchers("/api/v1/admin/moderation/**").hasAuthority("ROLE_ADMIN")
        .requestMatchers("/api/v1/admin/kafka/**").hasAuthority("ROLE_ADMIN")
        .requestMatchers("/api/v1/admin/outbox/**").hasAuthority("ROLE_ADMIN")
        .requestMatchers("/api/v1/admin/flash-sale/**").hasAuthority("ROLE_ADMIN")
        .requestMatchers("/api/v1/seller/flash-sale/**").hasAuthority("ROLE_SELLER")
        .requestMatchers(HttpMethod.POST, "/api/v1/flash-sale/lines/validate")
          .hasAnyAuthority("ROLE_ORDER_SERVICE", "ROLE_ADMIN")
        .requestMatchers(HttpMethod.GET, "/api/v1/flash-sale/**").permitAll()
        .requestMatchers(HttpMethod.PATCH, "/api/v1/products/*/approval", "/api/v1/products/*/active").hasAuthority("ROLE_ADMIN")
        .requestMatchers(HttpMethod.POST, "/api/v1/catalog-submissions/**").hasAuthority("ROLE_SELLER")
        .requestMatchers(HttpMethod.POST, "/api/v1/products/submissions").hasAuthority("ROLE_SELLER")
        .requestMatchers(HttpMethod.PUT, "/api/v1/products/*/submission").hasAuthority("ROLE_SELLER")
        .requestMatchers(HttpMethod.GET, "/api/v1/brands/**", "/api/v1/categories/**", "/api/v1/products/**",
          "/api/v1/listings/**", "/api/v1/skus/**", "/api/v1/reviews/**", "/api/v1/listing-media/**",
          "/api/v1/listing-highlights/**", "/api/v1/review-images/**").permitAll()
        .requestMatchers("/api/v1/brands/**").hasAnyAuthority("brand:manage", "ROLE_ADMIN")
        .requestMatchers("/api/v1/categories/**").hasAnyAuthority("category:manage", "ROLE_ADMIN")
        .requestMatchers("/api/v1/products/**").hasAnyAuthority("product:manage", "ROLE_ADMIN")
        .requestMatchers("/api/v1/skus/*/specifications/**").hasAnyAuthority("ROLE_SELLER", "ROLE_ADMIN")
        .requestMatchers("/api/v1/skus/**").hasAnyAuthority("ROLE_SELLER", "ROLE_ADMIN")
        .requestMatchers("/api/v1/listings/**").hasAnyAuthority("ROLE_SELLER", "ROLE_ADMIN")
        .requestMatchers("/api/v1/listing-media/**").hasAnyAuthority("ROLE_SELLER", "ROLE_ADMIN")
        .requestMatchers("/api/v1/listing-highlights/**").hasAnyAuthority("ROLE_SELLER", "ROLE_ADMIN")
        .requestMatchers(HttpMethod.POST, "/api/v1/reviews/**").hasAnyAuthority("review:create", "ROLE_ADMIN")
        .requestMatchers(HttpMethod.PUT, "/api/v1/reviews/**").hasAnyAuthority("review:manage-own", "review:moderate", "ROLE_ADMIN")
        .requestMatchers(HttpMethod.DELETE, "/api/v1/reviews/**").hasAnyAuthority("review:manage-own", "review:moderate", "ROLE_ADMIN")
        .requestMatchers("/api/v1/review-images/**").hasAnyAuthority("review:create", "review:manage-own", "review:moderate", "ROLE_ADMIN")
        // Inventory authorization is enforced in InventoryService against the SKU -> Listing -> Seller membership.
        .requestMatchers("/api/v1/inventory-reservations/**").hasAnyAuthority("ROLE_ADMIN", "ROLE_ORDER_SERVICE")
        .requestMatchers(HttpMethod.GET, "/api/v1/inventories/by-sku/**").hasAnyAuthority("ROLE_ADMIN", "ROLE_ORDER_SERVICE")
        .requestMatchers(HttpMethod.POST, "/api/v1/inventories/*/adjustments").hasAnyAuthority("ROLE_ADMIN", "ROLE_ORDER_SERVICE", "ROLE_SELLER")
        .requestMatchers(HttpMethod.GET, "/api/v1/inventories").hasAuthority("ROLE_ADMIN")
        .requestMatchers("/api/v1/inventories/**").authenticated()
        .anyRequest().authenticated())
      .oauth2ResourceServer(oauth2 -> oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(converter)))
      .build();
  }
}
