package com.example.product_services.flash_sale.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

@Entity
@Table(name = "flash_sales")
public class FlashSaleEntity {

  @Id
  @GeneratedValue(strategy = GenerationType.UUID)
  @Column(name = "id", nullable = false)
  private UUID id;

  @Column(name = "name", nullable = false, length = 200)
  private String name;

  @Column(name = "status", nullable = false, length = 16)
  private String status = "DRAFT";

  @Column(name = "registration_start_at", nullable = false)
  private Instant registrationStartAt;

  @Column(name = "registration_end_at", nullable = false)
  private Instant registrationEndAt;

  @Column(name = "sale_start_at", nullable = false)
  private Instant saleStartAt;

  @Column(name = "sale_end_at", nullable = false)
  private Instant saleEndAt;

  @Column(name = "closed_at")
  private Instant closedAt;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false, updatable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public FlashSaleEntity() {}

  public UUID getId() { return id; }
  public String getName() { return name; }
  public void setName(String v) { name = v; }
  public String getStatus() { return status; }
  public void setStatus(String v) { status = v; }
  public Instant getRegistrationStartAt() { return registrationStartAt; }
  public void setRegistrationStartAt(Instant v) { registrationStartAt = v; }
  public Instant getRegistrationEndAt() { return registrationEndAt; }
  public void setRegistrationEndAt(Instant v) { registrationEndAt = v; }
  public Instant getSaleStartAt() { return saleStartAt; }
  public void setSaleStartAt(Instant v) { saleStartAt = v; }
  public Instant getSaleEndAt() { return saleEndAt; }
  public void setSaleEndAt(Instant v) { saleEndAt = v; }
  public Instant getClosedAt() { return closedAt; }
  public void setClosedAt(Instant v) { closedAt = v; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
}
