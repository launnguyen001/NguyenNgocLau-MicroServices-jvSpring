package com.example.shipping_service.config;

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
import org.springframework.security.oauth2.jwt.*;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestClient;

@Configuration
public class ShippingConfig {
  @Bean RestClient.Builder shippingRestClientBuilder() { return RestClient.builder(); }
  @Bean SecretKey shippingJwtKey(@Value("${security.jwt.secret-base64}") String encoded) {
    byte[] bytes = Base64.getDecoder().decode(encoded);
    if (bytes.length < 32) throw new IllegalStateException("JWT key must contain at least 256 bits.");
    return new SecretKeySpec(bytes, "HmacSHA256");
  }
  @Bean JwtDecoder shippingJwtDecoder(SecretKey shippingJwtKey) {
    return NimbusJwtDecoder.withSecretKey(shippingJwtKey).macAlgorithm(MacAlgorithm.HS256).build();
  }
  @Bean JwtAuthenticationConverter shippingJwtConverter() {
    var converter = new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(jwt -> {
      Object claim = jwt.getClaims().get("authorities");
      if (!(claim instanceof java.util.Collection<?> values)) return java.util.List.of();
      return values.stream().filter(String.class::isInstance).map(String.class::cast)
        .map(SimpleGrantedAuthority::new).map(GrantedAuthority.class::cast).toList();
    });
    return converter;
  }
  @Bean SecurityFilterChain shippingSecurity(HttpSecurity http, JwtAuthenticationConverter shippingJwtConverter) throws Exception {
    return http.csrf(AbstractHttpConfigurer::disable).sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(a -> a.requestMatchers("/actuator/health", "/api/v1/shipping/webhooks/**").permitAll()
        .requestMatchers(HttpMethod.POST, "/api/v1/shipments/orders/*/cancel").permitAll()
        .anyRequest().authenticated())
      .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(shippingJwtConverter))).build();
  }
}
