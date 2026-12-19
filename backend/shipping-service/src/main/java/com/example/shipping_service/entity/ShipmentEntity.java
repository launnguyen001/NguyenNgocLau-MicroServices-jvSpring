package com.example.shipping_service.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity @Table(name="shipments", uniqueConstraints=@UniqueConstraint(name="uq_shipments_order_seller",columnNames={"order_id","seller_id"}))
public class ShipmentEntity {
  @Id private UUID id;
  @Column(name="order_id",nullable=false) private UUID orderId;
  @Column(name="customer_id") private UUID customerId;
  @Column(name="seller_id",nullable=false) private UUID sellerId;
  @Column(name="carrier_provider",nullable=false,length=12) private String provider;
  @Column(name="shipping_quote_id") private UUID shippingQuoteId;
  @Column(name="shipping_fee",nullable=false) private long shippingFee;
  @Column(name="shipment_status",nullable=false,length=24) private String status;
  @Column(name="carrier_order_code",length=64) private String carrierOrderCode;
  @Column(name="create_failure_code",length=80) private String createFailureCode;
  @Column(name="create_failure_description",columnDefinition="text") private String createFailureDescription;
  @Column(name="address_snapshot",nullable=false,columnDefinition="text") private String addressSnapshot;
  @Column(name="items_snapshot",nullable=false,columnDefinition="text") private String itemsSnapshot;
  @Column(name="created_at",nullable=false) private Instant createdAt;
  @Column(name="updated_at",nullable=false) private Instant updatedAt;
  public ShipmentEntity(){}
  public UUID getId(){return id;} public void setId(UUID v){id=v;}
  public UUID getOrderId(){return orderId;} public void setOrderId(UUID v){orderId=v;}
  public UUID getCustomerId(){return customerId;} public void setCustomerId(UUID v){customerId=v;}
  public UUID getSellerId(){return sellerId;} public void setSellerId(UUID v){sellerId=v;}
  public String getProvider(){return provider;} public void setProvider(String v){provider=v;}
  public UUID getShippingQuoteId(){return shippingQuoteId;} public void setShippingQuoteId(UUID v){shippingQuoteId=v;}
  public long getShippingFee(){return shippingFee;} public void setShippingFee(long v){shippingFee=v;}
  public String getStatus(){return status;} public void setStatus(String v){status=v;}
  public String getCarrierOrderCode(){return carrierOrderCode;} public void setCarrierOrderCode(String v){carrierOrderCode=v;}
  public String getCreateFailureCode(){return createFailureCode;} public void setCreateFailureCode(String v){createFailureCode=v;}
  public String getCreateFailureDescription(){return createFailureDescription;} public void setCreateFailureDescription(String v){createFailureDescription=v;}
  public String getAddressSnapshot(){return addressSnapshot;} public void setAddressSnapshot(String v){addressSnapshot=v;}
  public String getItemsSnapshot(){return itemsSnapshot;} public void setItemsSnapshot(String v){itemsSnapshot=v;}
  public Instant getCreatedAt(){return createdAt;} public void setCreatedAt(Instant v){createdAt=v;}
  public Instant getUpdatedAt(){return updatedAt;} public void setUpdatedAt(Instant v){updatedAt=v;}
}
