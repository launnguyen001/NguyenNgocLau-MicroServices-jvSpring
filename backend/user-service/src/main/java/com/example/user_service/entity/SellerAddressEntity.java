package com.example.user_service.entity;

import com.example.user_service.enums.SellerAddressType;
import jakarta.persistence.*;
import java.time.Instant;
import java.math.BigDecimal;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.type.SqlTypes;

@Entity
@Table(name = "seller_addresses")
public class SellerAddressEntity {

  @Id
  @Column(name = "id", nullable = false)
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @ManyToOne(fetch = FetchType.LAZY, optional = false)
  @JoinColumn(name = "seller_id", nullable = false)
  private SellerProfileEntity sellerProfile;

  @Enumerated(EnumType.STRING)
  @Column(name = "address_type", length = 24, nullable = false)
  private SellerAddressType addressType;

  @Column(name = "contact_name", length = 160, nullable = false)
  private String contactName;

  @Column(name = "contact_phone_e164", length = 16, nullable = false)
  private String contactPhoneE164;

  @JdbcTypeCode(SqlTypes.CHAR)
  @Column(name = "country_code", length = 2, nullable = false)
  private String countryCode;

  @Column(name = "postal_code", length = 20)
  private String postalCode;

  @Column(name = "region", length = 120)
  private String region;

  @Column(name = "city", length = 120, nullable = false)
  private String city;

  @Column(name = "district", length = 120)
  private String district;

  @Column(name = "ward", length = 120)
  private String ward;

  @Column(name = "address_line1", length = 255, nullable = false)
  private String addressLine1;

  @Column(name = "address_line2", length = 255)
  private String addressLine2;

  @Column(name = "latitude", precision = 10, scale = 7)
  private BigDecimal latitude;

  @Column(name = "longitude", precision = 10, scale = 7)
  private BigDecimal longitude;

  @Column(name = "is_default", nullable = false)
  private Boolean defaultAddress = false;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @UpdateTimestamp
  @Column(name = "updated_at", nullable = false)
  private Instant updatedAt;

  public SellerAddressEntity() {}

  public UUID getId() {
    return id;
  }

  public void setId(UUID id) {
    this.id = id;
  }

  public UUID getSellerId() {
    return sellerProfile == null ? null : sellerProfile.getId();
  }

  public SellerProfileEntity getSellerProfile() {
    return sellerProfile;
  }

  public void setSellerProfile(SellerProfileEntity sellerProfile) {
    this.sellerProfile = sellerProfile;
  }

  public SellerAddressType getAddressType() {
    return addressType;
  }

  public void setAddressType(SellerAddressType addressType) {
    this.addressType = addressType;
  }

  public String getContactName() {
    return contactName;
  }

  public void setContactName(String contactName) {
    this.contactName = contactName;
  }

  public String getContactPhoneE164() {
    return contactPhoneE164;
  }

  public void setContactPhoneE164(String contactPhoneE164) {
    this.contactPhoneE164 = contactPhoneE164;
  }

  public String getCountryCode() {
    return countryCode;
  }

  public void setCountryCode(String countryCode) {
    this.countryCode = countryCode;
  }

  public String getPostalCode() {
    return postalCode;
  }

  public void setPostalCode(String postalCode) {
    this.postalCode = postalCode;
  }

  public String getRegion() {
    return region;
  }

  public void setRegion(String region) {
    this.region = region;
  }

  public String getCity() {
    return city;
  }

  public void setCity(String city) {
    this.city = city;
  }

  public String getDistrict() {
    return district;
  }

  public void setDistrict(String district) {
    this.district = district;
  }

  public String getWard() {
    return ward;
  }

  public void setWard(String ward) {
    this.ward = ward;
  }

  public String getAddressLine1() {
    return addressLine1;
  }

  public void setAddressLine1(String addressLine1) {
    this.addressLine1 = addressLine1;
  }

  public String getAddressLine2() {
    return addressLine2;
  }

  public BigDecimal getLatitude() { return latitude; }
  public void setLatitude(BigDecimal latitude) { this.latitude = latitude; }
  public BigDecimal getLongitude() { return longitude; }
  public void setLongitude(BigDecimal longitude) { this.longitude = longitude; }

  public void setAddressLine2(String addressLine2) {
    this.addressLine2 = addressLine2;
  }

  public Boolean getDefaultAddress() {
    return defaultAddress;
  }

  public void setDefaultAddress(Boolean defaultAddress) {
    this.defaultAddress = defaultAddress;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }

  public Instant getUpdatedAt() {
    return updatedAt;
  }

  public void setUpdatedAt(Instant updatedAt) {
    this.updatedAt = updatedAt;
  }
}
