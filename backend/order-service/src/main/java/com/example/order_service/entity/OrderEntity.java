package com.example.order_service.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "customer_orders")
public class OrderEntity {
  @Id @JdbcTypeCode(SqlTypes.BINARY) private UUID id;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "customer_id", nullable = false) private UUID customerId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "master_order_id") private UUID masterOrderId;
  @Column(name = "source_order", nullable = false, length = 16) private String sourceOrder = "NORMAL";
  @Column(name = "customer_email", length = 320) private String customerEmail;
  @Column(nullable = false, length = 24) private String status;
  @Column(name = "cancel_requested_status", length = 24) private String cancelRequestedStatus;
  @Column(name = "cancel_requested_actor", length = 32) private String cancelRequestedActor;
  @Column(name = "cancel_reason_code", length = 80) private String cancelReasonCode;
  @Column(name = "cancel_reason_description", columnDefinition = "TEXT") private String cancelReasonDescription;
  @Column(nullable = false, precision = 19, scale = 4) private BigDecimal subtotal;
  @Column(name = "shipping_fee", nullable = false) private long shippingFee;
  @Column(name = "shipping_provider", nullable = false, length = 12) private String shippingProvider;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "shipping_quote_id") private UUID shippingQuoteId;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "pickup_address_id") private UUID pickupAddressId;
  @Column(nullable = false, length = 3) private String currency;
  @Column(name = "idempotency_key", nullable = false, unique = true, length = 160) private String idempotencyKey;
  @JdbcTypeCode(SqlTypes.BINARY) @Column(name = "address_id", nullable = false) private UUID addressId;
  @Column(name = "recipient_name", nullable = false, length = 160) private String recipientName;
  @Column(name = "recipient_phone", nullable = false, length = 32) private String recipientPhone;
  @Column(name = "country_code", nullable = false, length = 2) private String countryCode;
  @Column(name = "postal_code", length = 24) private String postalCode;
  @Column(length = 120) private String region;
  @Column(nullable = false, length = 120) private String city;
  @Column(length = 120) private String district;
  @Column(length = 120) private String ward;
  @Column(name = "address_line1", nullable = false, length = 240) private String addressLine1;
  @Column(name = "address_line2", length = 240) private String addressLine2;
  @CreationTimestamp @Column(name = "created_at", nullable = false, updatable = false) private Instant createdAt;
  @UpdateTimestamp @Column(name = "updated_at", nullable = false) private Instant updatedAt;
  @OneToMany(mappedBy = "order", cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.LAZY)
  private List<OrderItemEntity> items = new ArrayList<>();

  public OrderEntity() {}
  public UUID getId() { return id; }
  public void setId(UUID v) { id = v; }
  public UUID getCustomerId() { return customerId; }
  public void setCustomerId(UUID v) { customerId = v; }
  public UUID getMasterOrderId() { return masterOrderId; }
  public void setMasterOrderId(UUID v) { masterOrderId = v; }
  public String getSourceOrder() { return sourceOrder; }
  public void setSourceOrder(String v) { sourceOrder = v; }
  public String getCustomerEmail() { return customerEmail; }
  public void setCustomerEmail(String v) { customerEmail = v; }
  public String getStatus() { return status; }
  public void setStatus(String v) { status = v; }
  public String getCancelRequestedStatus() { return cancelRequestedStatus; }
  public void setCancelRequestedStatus(String v) { cancelRequestedStatus = v; }
  public String getCancelRequestedActor() { return cancelRequestedActor; }
  public void setCancelRequestedActor(String v) { cancelRequestedActor = v; }
  public String getCancelReasonCode() { return cancelReasonCode; }
  public void setCancelReasonCode(String v) { cancelReasonCode = v; }
  public String getCancelReasonDescription() { return cancelReasonDescription; }
  public void setCancelReasonDescription(String v) { cancelReasonDescription = v; }
  public BigDecimal getSubtotal() { return subtotal; }
  public void setSubtotal(BigDecimal v) { subtotal = v; }
  public long getShippingFee() { return shippingFee; }
  public void setShippingFee(long v) { shippingFee = v; }
  public String getShippingProvider() { return shippingProvider; }
  public void setShippingProvider(String v) { shippingProvider = v; }
  public UUID getShippingQuoteId() { return shippingQuoteId; }
  public void setShippingQuoteId(UUID v) { shippingQuoteId = v; }
  public UUID getPickupAddressId() { return pickupAddressId; }
  public void setPickupAddressId(UUID v) { pickupAddressId = v; }
  public String getCurrency() { return currency; }
  public void setCurrency(String v) { currency = v; }
  public String getIdempotencyKey() { return idempotencyKey; }
  public void setIdempotencyKey(String v) { idempotencyKey = v; }
  public UUID getAddressId() { return addressId; }
  public void setAddressId(UUID v) { addressId = v; }
  public String getRecipientName() { return recipientName; }
  public void setRecipientName(String v) { recipientName = v; }
  public String getRecipientPhone() { return recipientPhone; }
  public void setRecipientPhone(String v) { recipientPhone = v; }
  public String getCountryCode() { return countryCode; }
  public void setCountryCode(String v) { countryCode = v; }
  public String getPostalCode() { return postalCode; }
  public void setPostalCode(String v) { postalCode = v; }
  public String getRegion() { return region; }
  public void setRegion(String v) { region = v; }
  public String getCity() { return city; }
  public void setCity(String v) { city = v; }
  public String getDistrict() { return district; }
  public void setDistrict(String v) { district = v; }
  public String getWard() { return ward; }
  public void setWard(String v) { ward = v; }
  public String getAddressLine1() { return addressLine1; }
  public void setAddressLine1(String v) { addressLine1 = v; }
  public String getAddressLine2() { return addressLine2; }
  public void setAddressLine2(String v) { addressLine2 = v; }
  public Instant getCreatedAt() { return createdAt; }
  public Instant getUpdatedAt() { return updatedAt; }
  public List<OrderItemEntity> getItems() { return items; }
}
