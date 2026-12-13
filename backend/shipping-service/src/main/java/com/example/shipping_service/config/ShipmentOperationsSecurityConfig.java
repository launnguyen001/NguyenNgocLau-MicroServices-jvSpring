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
 @Bean JwtDecoder shipmentOperationsJwtDecoder(@Value("${security.jwt.secret-base64}") String value){
  byte[] secret=Base64.getDecoder().decode(value);
  if(secret.length<32)throw new IllegalStateException("JWT key must contain at least 256 bits.");
  SecretKey key=new SecretKeySpec(secret,"HmacSHA256");
  return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
 }
 @Bean @Order(1)
 SecurityFilterChain shipmentOperationsSecurity(HttpSecurity http,JwtDecoder shipmentOperationsJwtDecoder)throws Exception{
  JwtAuthenticationConverter converter=new JwtAuthenticationConverter();
  converter.setJwtGrantedAuthoritiesConverter(jwt->{
   Object claim=jwt.getClaims().get("authorities");
   if(!(claim instanceof Collection<?> values))return List.of();
   return values.stream().filter(String.class::isInstance).map(String.class::cast).map(SimpleGrantedAuthority::new).map(GrantedAuthority.class::cast).toList();
  });
  return http.securityMatcher("/api/v1/shipments/operations/**")
   .csrf(AbstractHttpConfigurer::disable)
   .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
   .authorizeHttpRequests(a->a.anyRequest().hasAnyAuthority("ROLE_ADMIN","ROLE_SELLER"))
   .oauth2ResourceServer(o->o.jwt(j->j.decoder(shipmentOperationsJwtDecoder).jwtAuthenticationConverter(converter))).build();
 }
}