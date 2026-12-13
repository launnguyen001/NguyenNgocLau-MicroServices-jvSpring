package com.example.user_service.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.hibernate.annotations.CreationTimestamp;

@Entity
@Table(name = "roles")
public class RoleEntity {

  @Id
  @Column(name = "id", nullable = false)
  @GeneratedValue(strategy = GenerationType.UUID)
  private UUID id;

  @Column(name = "role_code", length = 48, nullable = false)
  private String roleCode;

  @Column(name = "description", length = 255)
  private String description;

  @CreationTimestamp
  @Column(name = "created_at", nullable = false)
  private Instant createdAt;

  @OneToMany(mappedBy = "role")
  private List<UserRoleEntity> userRoles = new ArrayList<>();

  @OneToMany(mappedBy = "role")
  private List<RolePermissionEntity> rolePermissions = new ArrayList<>();

  protected RoleEntity() {}

  public UUID getId() {
    return id;
  }

  public void setId(UUID id) {
    this.id = id;
  }

  public String getRoleCode() {
    return roleCode;
  }

  public void setRoleCode(String roleCode) {
    this.roleCode = roleCode;
  }

  public String getDescription() {
    return description;
  }

  public void setDescription(String description) {
    this.description = description;
  }

  public Instant getCreatedAt() {
    return createdAt;
  }

  public void setCreatedAt(Instant createdAt) {
    this.createdAt = createdAt;
  }

  public List<UserRoleEntity> getUserRoles() {
    return userRoles;
  }

  public List<RolePermissionEntity> getRolePermissions() {
    return rolePermissions;
  }
}
