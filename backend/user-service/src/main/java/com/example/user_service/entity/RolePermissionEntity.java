package com.example.user_service.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "role_permissions")
public class RolePermissionEntity {
    @EmbeddedId
    private RolePermissionId id;

    protected RolePermissionEntity() {}
    public RolePermissionId getId() { return id; }
    public void setId(RolePermissionId id) { this.id = id; }
}
