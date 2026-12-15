package com.example.product_services.controller;
import com.example.product_services.service.CatalogModerationService;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
@RestController @RequestMapping("/api/v1/admin/moderation")
public class CatalogModerationController {
 private final CatalogModerationService service;
 public CatalogModerationController(CatalogModerationService service){this.service=service;}
 @GetMapping("/{resource}")
 public List<Map<String,Object>> list(@PathVariable String resource,@RequestParam(required=false) String status,@RequestParam(defaultValue="0") int page,@RequestParam(defaultValue="20") int size){
  if(page<0||size<1||size>100)throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"page must be >= 0 and size must be between 1 and 100.");
  return service.list(resource,status,size,Math.multiplyExact(page,size));
 }
 @GetMapping("/pending-counts")
 public Map<String,Long> pendingCounts(){return service.pendingCounts();}
 @PatchMapping("/{resource}/{id}")
 public Map<String,Object> moderate(@PathVariable String resource,@PathVariable UUID id,@Valid @RequestBody ModerationRequest request){
  var authentication=SecurityContextHolder.getContext().getAuthentication();
  if(!(authentication instanceof JwtAuthenticationToken jwt))throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Admin authentication is required.");
  UUID actor;try{actor=UUID.fromString(jwt.getToken().getSubject());}catch(IllegalArgumentException ex){throw new ResponseStatusException(HttpStatus.UNAUTHORIZED,"Invalid JWT subject.");}
  return service.moderate(resource,id,request.status(),request.reason(),actor);
 }
 public record ModerationRequest(@NotBlank String status,String reason){}
}
