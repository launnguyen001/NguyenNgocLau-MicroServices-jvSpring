package com.example.order_service.config;
import org.springframework.core.annotation.Order;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
@Configuration
public class OrderOperationsSecurityConfig {
 @Bean @Order(1)
 SecurityFilterChain orderOperationsSecurity(HttpSecurity http,JwtAuthenticationConverter orderJwtConverter)throws Exception{
  return http.securityMatcher("/api/v1/orders/operations/**", "/api/v1/admin/outbox/**")
   .csrf(AbstractHttpConfigurer::disable)
   .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
   .authorizeHttpRequests(a->a.requestMatchers("/api/v1/admin/outbox/**").hasAuthority("ROLE_ADMIN")\n    .anyRequest().hasAnyAuthority("ROLE_ADMIN","ROLE_SELLER"))
   .oauth2ResourceServer(o->o.jwt(j->j.jwtAuthenticationConverter(orderJwtConverter))).build();
 }
}