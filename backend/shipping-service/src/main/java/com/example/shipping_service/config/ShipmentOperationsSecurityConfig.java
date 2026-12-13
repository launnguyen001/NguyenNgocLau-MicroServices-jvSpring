package com.example.shipping_service.config;
import java.util.Base64;
import java.util.Collection;
import java.util.List;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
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
@Configuration
public class ShipmentOperationsSecurityConfig {
 @Bean @Order(1)
 SecurityFilterChain shipmentOperationsSecurity(HttpSecurity http,@Value("${security.jwt.secret-base64}") String value)throws Exception{
  byte[] secret=Base64.getDecoder().decode(value);
  if(secret.length<32)throw new IllegalStateException("JWT key must contain at least 256 bits.");
  SecretKey key=new SecretKeySpec(secret,"HmacSHA256");
  JwtDecoder decoder=NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
  JwtAuthenticationConverter converter=new JwtAuthenticationConverter();
  converter.setJwtGrantedAuthoritiesConverter(jwt->{
   Object claim=jwt.getClaims().get("authorities");
   if(!(claim instanceof Collection<?> values))return List.of();
   return values.stream().filter(String.class::isInstance).map(String.class::cast).map(SimpleGrantedAuthority::new).map(GrantedAuthority.class::cast).toList();
  });
  return http.securityMatcher("/api/v1/shipments/operations/**", "/api/v1/shipments/orders/*/picked-up")
   .csrf(AbstractHttpConfigurer::disable)
   .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
   .authorizeHttpRequests(a->a.requestMatchers("/api/v1/shipments/operations/**").hasAnyAuthority("ROLE_ADMIN","ROLE_SELLER")
    .requestMatchers("/api/v1/shipments/orders/*/picked-up").hasAnyAuthority("ROLE_ADMIN","ROLE_SELLER","ROLE_CUSTOMER"))
   .oauth2ResourceServer(o->o.jwt(j->j.decoder(decoder).jwtAuthenticationConverter(converter))).build();
 }
}