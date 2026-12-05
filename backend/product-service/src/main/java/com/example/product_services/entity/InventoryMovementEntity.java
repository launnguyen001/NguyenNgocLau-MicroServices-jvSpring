package com.example.product_services.entity;
import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
@Entity @Table(name="inventory_movements")
public class InventoryMovementEntity {
 @Id @GeneratedValue(strategy=GenerationType.UUID) @Column(name="id",nullable=false) private UUID id;
 @Column(name="inventory_id",nullable=false) private UUID inventoryId;
 @Column(name="reservation_id") private UUID reservationId;
 @Column(name="movement_type",nullable=false,length=20) private String movementType;
 @Column(name="on_hand_delta",nullable=false) private long onHandDelta;
 @Column(name="reserved_delta",nullable=false) private long reservedDelta;
 @Column(name="reference_type",length=40) private String referenceType;
 @Column(name="reference_id") private UUID referenceId;
 @Column(name="reason",length=500) private String reason;
 @Column(name="idempotency_key",length=160) private String idempotencyKey;
 @CreationTimestamp @Column(name="created_at",nullable=false,updatable=false) private Instant createdAt;
 public InventoryMovementEntity(){}
 public UUID getId(){return id;} public UUID getInventoryId(){return inventoryId;} public void setInventoryId(UUID v){inventoryId=v;}
 public void setMovementType(String v){movementType=v;} public void setOnHandDelta(long v){onHandDelta=v;} public void setReservedDelta(long v){reservedDelta=v;}
 public void setReferenceType(String v){referenceType=v;} public void setReferenceId(UUID v){referenceId=v;} public void setReason(String v){reason=v;}
 public String getIdempotencyKey(){return idempotencyKey;} public void setIdempotencyKey(String v){idempotencyKey=v;}
 public long getOnHandDelta(){return onHandDelta;} public Instant getCreatedAt(){return createdAt;}
}