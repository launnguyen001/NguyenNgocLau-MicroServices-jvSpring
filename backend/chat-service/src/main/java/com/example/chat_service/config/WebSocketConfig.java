package com.example.chat_service.config;

import com.example.chat_service.websocket.StompJwtChannelInterceptor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {
  private final StompJwtChannelInterceptor interceptor;
  public WebSocketConfig(StompJwtChannelInterceptor interceptor){this.interceptor=interceptor;}
  @Override public void configureMessageBroker(MessageBrokerRegistry r){
    r.enableSimpleBroker("/queue"); r.setApplicationDestinationPrefixes("/app"); r.setUserDestinationPrefix("/user");
  }
  @Override public void registerStompEndpoints(StompEndpointRegistry r){r.addEndpoint("/ws").setAllowedOriginPatterns("*");}
  @Override public void configureClientInboundChannel(ChannelRegistration r){r.interceptors(interceptor);}
}