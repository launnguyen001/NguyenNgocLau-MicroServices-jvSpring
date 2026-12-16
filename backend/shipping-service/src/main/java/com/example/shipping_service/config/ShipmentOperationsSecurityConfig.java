package com.example.shipping_service.config;
import org.springframework.core.annotation.Order;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.web.SecurityFilterChain;
@Configuration
public class ShipmentOperationsSecurityConfig {
 @Bean @Order(1)
 SecurityFilterChain shipmentOperationsSecurity(HttpSecurity http,JwtDecoder shippingJwtDecoder,JwtAuthenticationConverter shippingJwtConverter)throws Exception{
  return http.securityMatcher("/api/v1/shipments/operations/**", "/api/v1/shipments/orders/*/picked-up", "/api/v1/admin/outbox/**")
   .csrf(AbstractHttpConfigurer::disable)
   .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
   .authorizeHttpRequests(a->a.requestMatchers("/api/v1/admin/outbox/**").hasAuthority("ROLE_ADMIN")\n    .requestMatchers("/api/v1/shipments/operations/**").hasAnyAuthority("ROLE_ADMIN","ROLE_SELLER")
    .requestMatchers("/api/v1/shipments/orders/*/picked-up").hasAnyAuthority("ROLE_ADMIN","ROLE_SELLER","ROLE_CUSTOMER"))
   .oauth2ResourceServer(o->o.jwt(j->j.decoder(shippingJwtDecoder).jwtAuthenticationConverter(shippingJwtConverter))).build();
 }
}