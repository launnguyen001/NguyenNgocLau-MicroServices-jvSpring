package com.example.user_service.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "seller_memberships")
public class SellerMembershipEntity {
    @EmbeddedId
    private SellerMembershipId id;
    @Column(name = "member_role", nullable = false)
    private String memberRole;
    @Column(name = "membership_status", nullable = false)
    private String membershipStatus;
    @Column(name = "invited_by_user_id", nullable = true)
    private UUID invitedByUserId;
    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SellerMembershipEntity() {}
    public SellerMembershipId getId() { return id; }
    public void setId(SellerMembershipId id) { this.id = id; }
    public String getMemberRole() { return memberRole; }
    public void setMemberRole(String memberRole) { this.memberRole = memberRole; }
    public String getMembershipStatus() { return membershipStatus; }
    public void setMembershipStatus(String membershipStatus) { this.membershipStatus = membershipStatus; }
    public UUID getInvitedByUserId() { return invitedByUserId; }
    public void setInvitedByUserId(UUID invitedByUserId) { this.invitedByUserId = invitedByUserId; }
    public Instant getCreatedAt() { return createdAt; }
    public void setCreatedAt(Instant createdAt) { this.createdAt = createdAt; }
}
