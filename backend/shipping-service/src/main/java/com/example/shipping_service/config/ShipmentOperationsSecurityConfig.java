package com.example.shipping_service.config;
import org.springframework.core.annotation.Order;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
@Configuration
public class ShipmentOperationsSecurityConfig {
 @Bean @Order(1)
 SecurityFilterChain shipmentOperationsSecurity(HttpSecurity http,JwtAuthenticationConverter jwtAuthenticationConverter)throws Exception{
  return http.securityMatcher("/api/v1/shipments/operations/**")
   .csrf(AbstractHttpConfigurer::disable)
   .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
   .authorizeHttpRequests(a->a.anyRequest().hasAnyAuthority("ROLE_ADMIN","ROLE_SELLER"))
   .oauth2ResourceServer(o->o.jwt(j->j.jwtAuthenticationConverter(jwtAuthenticationConverter))).build();
 }
}