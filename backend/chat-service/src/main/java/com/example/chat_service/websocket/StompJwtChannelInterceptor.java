package com.example.chat_service.websocket;

import java.util.ArrayList;
import java.util.List;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.stereotype.Component;

@Component
public class StompJwtChannelInterceptor implements ChannelInterceptor {
  private final JwtDecoder decoder;
  public StompJwtChannelInterceptor(JwtDecoder decoder){this.decoder=decoder;}
  @Override public Message<?> preSend(Message<?> message,MessageChannel channel){
    StompHeaderAccessor accessor=MessageHeaderAccessor.getAccessor(message,StompHeaderAccessor.class);
    if(accessor==null||accessor.getCommand()!=StompCommand.CONNECT)return message;
    String header=accessor.getFirstNativeHeader("Authorization");
    if(header==null||!header.startsWith("Bearer "))throw new IllegalArgumentException("Bearer token required for WebSocket CONNECT.");
    Jwt jwt=decoder.decode(header.substring(7));
    List<SimpleGrantedAuthority> authorities=new ArrayList<>();
    Object claim=jwt.getClaims().get("authorities");
    if(claim instanceof List<?> values) values.stream().filter(String.class::isInstance).map(String.class::cast).map(SimpleGrantedAuthority::new).forEach(authorities::add);
    accessor.setUser(new UsernamePasswordAuthenticationToken(jwt.getSubject(),null,authorities));
    return message;
  }
}