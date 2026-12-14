package com.example.chat_service.client;

import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Component
public class UserDirectoryClient {
  private final RestClient client; private final String token;
  public UserDirectoryClient(RestClient.Builder builder,@Value("${services.user-service.base-url}") String baseUrl,@Value("${services.internal.token:}") String token){
    client=builder.baseUrl(baseUrl).build(); this.token=token;
  }
  public UserSnapshot getUser(UUID id){
    try{return client.get().uri("/api/v1/internal/users/{id}/directory",id).header("X-Internal-Service-Token",token).retrieve().body(UserSnapshot.class);}
    catch(RestClientResponseException ex){if(ex.getStatusCode().value()==404)return null;throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"User Service could not verify chat participant.",ex);}
    catch(RestClientException ex){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"User Service could not verify chat participant.",ex);}
  }
  public List<UserSnapshot> search(String q,int limit){
    try{UserSnapshot[] a=client.get().uri(u->u.path("/api/v1/internal/users/directory/search").queryParam("q",q).queryParam("limit",limit).build()).header("X-Internal-Service-Token",token).retrieve().body(UserSnapshot[].class);return a==null?List.of():List.of(a);}
    catch(RestClientException ex){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"User Service directory is unavailable.",ex);}
  }
  public List<UserSnapshot> sellerRecipients(UUID id){
    try{UserSnapshot[] a=client.get().uri("/api/v1/internal/sellers/{id}/notification-recipients",id).header("X-Internal-Service-Token",token).retrieve().body(UserSnapshot[].class);return a==null?List.of():List.of(a);}
    catch(RestClientException ex){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Could not resolve seller recipients.",ex);}
  }
  public List<UserSnapshot> adminRecipients(){
    try{UserSnapshot[] a=client.get().uri("/api/v1/internal/admins/notification-recipients").header("X-Internal-Service-Token",token).retrieve().body(UserSnapshot[].class);return a==null?List.of():List.of(a);}
    catch(RestClientException ex){throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,"Could not resolve admin recipients.",ex);}
  }
  public record UserSnapshot(UUID userId,String displayName,String avatarUrl){}
}