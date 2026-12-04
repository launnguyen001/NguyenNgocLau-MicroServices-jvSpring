package com.example.user_service.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "user_roles")
public class UserRoleEntity {
    @EmbeddedId
    private UserRoleId id;
    @Column(name = "assigned_at", nullable = false)
    private Instant assignedAt;

    protected UserRoleEntity() {}
    public UserRoleId getId() { return id; }
    public void setId(UserRoleId id) { this.id = id; }
    public Instant getAssignedAt() { return assignedAt; }
    public void setAssignedAt(Instant assignedAt) { this.assignedAt = assignedAt; }
}
