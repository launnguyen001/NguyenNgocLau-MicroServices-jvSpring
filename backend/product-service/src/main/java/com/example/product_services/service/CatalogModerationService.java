package com.example.product_services.service;
import java.util.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
@Service @Transactional
public class CatalogModerationService {
 private final JdbcTemplate jdbc;
 public CatalogModerationService(JdbcTemplate jdbc){this.jdbc=jdbc;}
 @Transactional(readOnly=true)
 public List<Map<String,Object>> list(String resource,String status,int limit,int offset){
  String state=status==null||status.isBlank()?("reviews".equals(resource)?"PENDING":"PENDING_REVIEW"):status.toUpperCase(Locale.ROOT);
  return switch(resource){
   case "brands"->{require(state,Set.of("PENDING_REVIEW","REJECTED","APPROVED"));yield jdbc.queryForList("SELECT id,name,slug,approval_status AS \"status\",is_active AS active,rejection_reason AS \"reason\",created_at AS \"createdAt\",submitted_at AS \"submittedAt\" FROM brands WHERE approval_status=? ORDER BY created_at DESC LIMIT ? OFFSET ?",state,limit,offset);}
   case "categories"->{require(state,Set.of("PENDING_REVIEW","REJECTED","APPROVED"));yield jdbc.queryForList("SELECT id,parent_category_id AS \"parentCategoryId\",name,slug,approval_status AS \"status\",is_active AS active,rejection_reason AS \"reason\",created_at AS \"createdAt\",submitted_at AS \"submittedAt\" FROM categories WHERE approval_status=? ORDER BY created_at DESC LIMIT ? OFFSET ?",state,limit,offset);}
   case "reviews"->{require(state,Set.of("PENDING","REJECTED","APPROVED"));yield jdbc.queryForList("SELECT id,product_id AS \"productId\",listing_id AS \"listingId\",customer_id AS \"customerId\",order_id AS \"orderId\",rating,title,body,review_status AS \"status\",moderation_reason AS \"reason\",created_at AS \"createdAt\" FROM reviews WHERE review_status=? ORDER BY created_at DESC LIMIT ? OFFSET ?",state,limit,offset);}
   default->throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown moderation resource.");
  };
 }
 public Map<String,Object> moderate(String resource,UUID id,String nextStatus,String reason,UUID actorId){
  String status=nextStatus==null?"":nextStatus.toUpperCase(Locale.ROOT);
  if(!Set.of("APPROVED","REJECTED").contains(status))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Moderation status must be APPROVED or REJECTED.");
  if("REJECTED".equals(status)&&(reason==null||reason.isBlank()))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"A rejection reason is required.");
  int changed=switch(resource){
   case "brands"->jdbc.update("UPDATE brands SET approval_status=?,reviewed_at=now(),reviewed_by_user_id=?,rejection_reason=?,updated_at=now() WHERE id=? AND approval_status IN ('PENDING_REVIEW','REJECTED')",status,actorId,"REJECTED".equals(status)?reason.trim():null,id);
   case "categories"->jdbc.update("UPDATE categories SET approval_status=?,reviewed_at=now(),reviewed_by_user_id=?,rejection_reason=?,updated_at=now() WHERE id=? AND approval_status IN ('PENDING_REVIEW','REJECTED')",status,actorId,"REJECTED".equals(status)?reason.trim():null,id);
   case "reviews"->jdbc.update("UPDATE reviews SET review_status=?,moderated_at=now(),moderated_by_user_id=?,moderation_reason=?,updated_at=now() WHERE id=? AND review_status IN ('PENDING','REJECTED')",status,actorId,"REJECTED".equals(status)?reason.trim():null,id);
   default->throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unknown moderation resource.");
  };
  if(changed==0)throw new ResponseStatusException(HttpStatus.CONFLICT,"Record does not exist or is not in a moderatable state.");
  String table=switch(resource){case "brands"->"brands";case "categories"->"categories";case "reviews"->"reviews";default->throw new IllegalStateException();};
  String column="reviews".equals(resource)?"review_status":"approval_status";
  return jdbc.queryForMap("SELECT id,"+column+" AS status,updated_at AS \"updatedAt\" FROM "+table+" WHERE id=?",id);
 }
 private void require(String value,Set<String> allowed){if(!allowed.contains(value))throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Invalid moderation status.");}
}