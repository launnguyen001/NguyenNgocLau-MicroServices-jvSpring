package com.example.product_services.service;
import com.example.product_services.dto.InventoryReservationDtos;
import com.example.product_services.entity.*;
import com.example.product_services.mapper.InventoryReservationMapper;
import com.example.product_services.repository.*;
import java.time.Instant;
import java.util.*;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
@Service @Transactional public class InventoryReservationService {
 private final InventoryReservationRepository reservations; private final InventoryRepository inventories; private final InventoryMovementRepository movements; private final InventoryReservationMapper mapper;
 public InventoryReservationService(InventoryReservationRepository r,InventoryRepository i,InventoryMovementRepository m,InventoryReservationMapper mapper){reservations=r;inventories=i;movements=m;this.mapper=mapper;}
 public InventoryReservationDtos.Response reserve(InventoryReservationDtos.CreateRequest r){var existing=reservations.findByIdempotencyKey(r.idempotencyKey().trim());if(existing.isPresent())return replay(existing.get(),r);
 InventoryEntity inventory=inventories.findByIdForUpdate(r.inventoryId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Inventory not found: "+r.inventoryId()));
 existing=reservations.findByIdempotencyKey(r.idempotencyKey().trim());if(existing.isPresent())return replay(existing.get(),r);
 long available=inventory.getOnHandQuantity()-inventory.getReservedQuantity();if(available<r.quantity())throw new ResponseStatusException(HttpStatus.CONFLICT,"Insufficient available stock");
 InventoryReservationEntity reservation=mapper.toEntity(r);reservation=reservations.saveAndFlush(reservation);
 inventory.setReservedQuantity(inventory.getReservedQuantity()+r.quantity());inventory.setVersion(inventory.getVersion()+1);inventories.save(inventory);
 recordMovement(inventory.getId(),reservation.getId(),"RESERVE",0,r.quantity(),r.orderId(),"Order stock reserved");
 return mapper.toResponse(reservation);}
 @Transactional(readOnly=true) public InventoryReservationDtos.Response get(UUID id){return mapper.toResponse(find(id));}
 @Transactional(readOnly=true) public Page<InventoryReservationDtos.Response> list(Pageable p){return reservations.findAll(p).map(mapper::toResponse);}
 public InventoryReservationDtos.Response release(UUID id){InventoryReservationEntity r=lockReservation(id);if("RELEASED".equals(r.getReservationStatus())||"EXPIRED".equals(r.getReservationStatus()))return mapper.toResponse(r);if(!"ACTIVE".equals(r.getReservationStatus()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Only active reservations can be released");releaseLocked(r,"RELEASED","Reservation released");return mapper.toResponse(r);}
 public InventoryReservationDtos.Response commit(UUID id){InventoryReservationEntity r=lockReservation(id);if("COMMITTED".equals(r.getReservationStatus()))return mapper.toResponse(r);if(!"ACTIVE".equals(r.getReservationStatus()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Only active reservations can be committed");if(!r.getExpiresAt().isAfter(Instant.now())){releaseLocked(r,"EXPIRED","Reservation expired before commit");return mapper.toResponse(r);}
 InventoryEntity i=inventories.findByIdForUpdate(r.getInventoryId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Inventory not found"));if(i.getOnHandQuantity()<r.getQuantity()||i.getReservedQuantity()<r.getQuantity())throw new ResponseStatusException(HttpStatus.CONFLICT,"Inventory aggregate is inconsistent with reservation");
 i.setOnHandQuantity(i.getOnHandQuantity()-r.getQuantity());i.setReservedQuantity(i.getReservedQuantity()-r.getQuantity());i.setVersion(i.getVersion()+1);inventories.save(i);
 r.setReservationStatus("COMMITTED");r.setCommittedAt(Instant.now());reservations.save(r);
 recordMovement(i.getId(),r.getId(),"COMMIT",-r.getQuantity(),-r.getQuantity(),r.getOrderId(),"Reservation committed");return mapper.toResponse(r);}
 @Scheduled(fixedDelayString="${PRODUCT_RESERVATION_EXPIRY_SCAN_MILLIS:30000}")
 public void expireReservations(){for(InventoryReservationEntity candidate:reservations.findTop100ByReservationStatusAndExpiresAtBeforeOrderByExpiresAtAsc("ACTIVE",Instant.now())){InventoryReservationEntity r=reservations.findByIdForUpdate(candidate.getId()).orElse(null);if(r!=null&&"ACTIVE".equals(r.getReservationStatus())&&!r.getExpiresAt().isAfter(Instant.now()))releaseLocked(r,"EXPIRED","Reservation expired");}}
 private void releaseLocked(InventoryReservationEntity r,String status,String reason){InventoryEntity i=inventories.findByIdForUpdate(r.getInventoryId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Inventory not found"));if(i.getReservedQuantity()<r.getQuantity())throw new ResponseStatusException(HttpStatus.CONFLICT,"Inventory reserved quantity is inconsistent");i.setReservedQuantity(i.getReservedQuantity()-r.getQuantity());i.setVersion(i.getVersion()+1);inventories.save(i);r.setReservationStatus(status);r.setReleasedAt(Instant.now());reservations.save(r);recordMovement(i.getId(),r.getId(),"RELEASE",0,-r.getQuantity(),r.getOrderId(),reason);}
 private void recordMovement(UUID inventoryId,UUID reservationId,String type,long onHandDelta,long reservedDelta,UUID orderId,String reason){InventoryMovementEntity m=new InventoryMovementEntity();m.setInventoryId(inventoryId);m.setReservationId(reservationId);m.setMovementType(type);m.setOnHandDelta(onHandDelta);m.setReservedDelta(reservedDelta);m.setReferenceType("ORDER");m.setReferenceId(orderId);m.setReason(reason);movements.save(m);}
 private InventoryReservationDtos.Response replay(InventoryReservationEntity existing,InventoryReservationDtos.CreateRequest r){if(!existing.getInventoryId().equals(r.inventoryId())||!existing.getOrderId().equals(r.orderId())||existing.getQuantity()!=r.quantity())throw new ResponseStatusException(HttpStatus.CONFLICT,"Idempotency key was already used for a different reservation");return mapper.toResponse(existing);}
 private InventoryReservationEntity find(UUID id){return reservations.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Reservation not found: "+id));}
 private InventoryReservationEntity lockReservation(UUID id){return reservations.findByIdForUpdate(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Reservation not found: "+id));}
}