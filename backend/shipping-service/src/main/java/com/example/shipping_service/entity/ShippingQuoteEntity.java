package com.example.shipping_service.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

@Entity @Table(name="shipping_quotes")
public class ShippingQuoteEntity {
  @Id private UUID id;
  @Column(name="customer_id") private UUID customerId;
  @Column(nullable=false,length=12) private String provider;
  @Column(nullable=false) private long amount;
  @JdbcTypeCode(SqlTypes.CHAR) @Column(nullable=false,length=3) private String currency;
  @Column(name="delivery_available",nullable=false) private boolean deliveryAvailable;
  @Column(name="provider_quote_name",length=120) private String providerQuoteName;
  @Column(name="request_snapshot",nullable=false,columnDefinition="text") private String requestSnapshot;
  @Column(name="response_snapshot",nullable=false,columnDefinition="text") private String responseSnapshot;
  @Column(name="expires_at",nullable=false) private Instant expiresAt;
  @Column(name="created_at",nullable=false) private Instant createdAt;
  public ShippingQuoteEntity() {}
  public UUID getId(){return id;} public void setId(UUID v){id=v;}
  public UUID getCustomerId(){return customerId;} public void setCustomerId(UUID v){customerId=v;}
  public String getProvider(){return provider;} public void setProvider(String v){provider=v;}
  public long getAmount(){return amount;} public void setAmount(long v){amount=v;}
  public String getCurrency(){return currency;} public void setCurrency(String v){currency=v;}
  public boolean isDeliveryAvailable(){return deliveryAvailable;} public void setDeliveryAvailable(boolean v){deliveryAvailable=v;}
  public String getProviderQuoteName(){return providerQuoteName;} public void setProviderQuoteName(String v){providerQuoteName=v;}
  public String getRequestSnapshot(){return requestSnapshot;} public void setRequestSnapshot(String v){requestSnapshot=v;}
  public String getResponseSnapshot(){return responseSnapshot;} public void setResponseSnapshot(String v){responseSnapshot=v;}
  public Instant getExpiresAt(){return expiresAt;} public void setExpiresAt(Instant v){expiresAt=v;}
  public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
}
