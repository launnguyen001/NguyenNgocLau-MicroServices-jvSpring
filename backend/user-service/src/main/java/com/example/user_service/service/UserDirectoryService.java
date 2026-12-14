package com.example.user_service.service;

import com.example.user_service.dto.UserDirectoryDtos;
import java.util.List;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class UserDirectoryService {
  private final JdbcTemplate jdbc;

  public UserDirectoryService(JdbcTemplate jdbc) {
    this.jdbc = jdbc;
  }

  public UserDirectoryDtos.User getActiveUser(UUID userId) {
    return jdbc.query("""
      SELECT u.id AS user_id,p.display_name,p.avatar_url
      FROM users u JOIN user_profiles p ON p.user_id=u.id
      WHERE u.id=? AND u.account_status='ACTIVE'
      """, rs -> rs.next()
        ? new UserDirectoryDtos.User(rs.getObject("user_id", UUID.class),
            rs.getString("display_name"), rs.getString("avatar_url"))
        : null, userId);
  }

  public List<UserDirectoryDtos.User> search(String query, int limit) {
    String term = query == null ? "" : query.trim().toLowerCase();
    if (term.length() < 2) return List.of();
    int safeLimit = Math.max(1, Math.min(limit, 30));
    return jdbc.query("""
      SELECT u.id AS user_id,p.display_name,p.avatar_url
      FROM users u JOIN user_profiles p ON p.user_id=u.id
      WHERE u.account_status='ACTIVE' AND lower(p.display_name) LIKE ?
      ORDER BY p.display_name
      LIMIT ?
      """, (rs, row) -> new UserDirectoryDtos.User(
        rs.getObject("user_id", UUID.class), rs.getString("display_name"), rs.getString("avatar_url")),
      "%" + term + "%", safeLimit);
  }

  public List<UserDirectoryDtos.SellerRecipient> sellerNotificationRecipients(UUID sellerId) {
    return jdbc.query("""
      SELECT u.id AS user_id,p.display_name,p.avatar_url,m.member_role
      FROM seller_memberships m
      JOIN users u ON u.id=m.user_id
      JOIN user_profiles p ON p.user_id=u.id
      JOIN seller_profiles s ON s.id=m.seller_id
      WHERE m.seller_id=? AND m.membership_status='ACTIVE'
        AND m.member_role IN ('OWNER','MANAGER')
        AND u.account_status='ACTIVE'
        AND s.account_status NOT IN ('SUSPENDED','CLOSED')
      ORDER BY CASE m.member_role WHEN 'OWNER' THEN 0 ELSE 1 END,p.display_name
      """, (rs, row) -> new UserDirectoryDtos.SellerRecipient(
        rs.getObject("user_id", UUID.class), rs.getString("display_name"),
        rs.getString("avatar_url"), rs.getString("member_role")), sellerId);
  }

  public List<UserDirectoryDtos.User> adminNotificationRecipients() {
    return jdbc.query("""
      SELECT u.id AS user_id,p.display_name,p.avatar_url
      FROM users u
      JOIN user_profiles p ON p.user_id=u.id
      JOIN user_roles ur ON ur.user_id=u.id
      JOIN roles r ON r.id=ur.role_id
      WHERE u.account_status='ACTIVE' AND r.role_code='ADMIN'
      ORDER BY u.id
      """, (rs, row) -> new UserDirectoryDtos.User(
        rs.getObject("user_id", UUID.class), rs.getString("display_name"), rs.getString("avatar_url")));
  }
}
