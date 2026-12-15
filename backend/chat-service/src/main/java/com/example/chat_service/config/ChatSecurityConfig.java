package com.example.chat_service.config;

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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.client.RestClient;

@Configuration
public class ChatSecurityConfig {
  @Bean RestClient.Builder chatRestClientBuilder() { return RestClient.builder(); }

  @Bean SecretKey chatJwtSecretKey(@Value("${security.jwt.secret-base64}") String value) {
    byte[] secret=Base64.getDecoder().decode(value);
    if(secret.length<32) throw new IllegalStateException("JWT secret must contain at least 256 bits.");
    return new SecretKeySpec(secret,"HmacSHA256");
  }
  @Bean JwtDecoder chatJwtDecoder(SecretKey chatJwtSecretKey) {
    return NimbusJwtDecoder.withSecretKey(chatJwtSecretKey).macAlgorithm(MacAlgorithm.HS256).build();
  }
  @Bean JwtAuthenticationConverter chatJwtAuthenticationConverter() {
    JwtAuthenticationConverter converter=new JwtAuthenticationConverter();
    converter.setJwtGrantedAuthoritiesConverter(jwt -> {
      Object claim=jwt.getClaims().get("authorities");
      if(!(claim instanceof Collection<?> values)) return List.of();
      return values.stream().filter(String.class::isInstance).map(String.class::cast)
        .map(SimpleGrantedAuthority::new).map(GrantedAuthority.class::cast).toList();
    });
    return converter;
  }
  @Bean SecurityFilterChain chatSecurityFilterChain(HttpSecurity http,JwtAuthenticationConverter chatJwtAuthenticationConverter) throws Exception {
    return http.csrf(AbstractHttpConfigurer::disable)
      .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
      .authorizeHttpRequests(a->a.requestMatchers("/actuator/health","/ws","/ws/**").permitAll().anyRequest().authenticated())
      .oauth2ResourceServer(o->o.jwt(j->j.jwtAuthenticationConverter(chatJwtAuthenticationConverter))).build();
  }
}
