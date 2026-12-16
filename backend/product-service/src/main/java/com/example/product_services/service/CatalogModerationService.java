package com.example.product_services.service;

import com.example.product_services.event.outbox.ProductDomainEventOutbox;

import com.example.product_services.dto.ProductDtos;
import com.example.product_services.dto.ProductListingDtos;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class CatalogModerationService {
  private final JdbcTemplate jdbc;
  private final ProductService products;
  private final ProductListingService listings;
  private final ListingSearchService listingSearch;
  private final ProductDomainEventOutbox eventOutbox;

  public CatalogModerationService(JdbcTemplate jdbc, ProductService products, ProductListingService listings, ListingSearchService listingSearch, ProductDomainEventOutbox eventOutbox) {
    this.jdbc = jdbc;
    this.products = products;
    this.listings = listings;
    this.listingSearch = listingSearch;
    this.eventOutbox = eventOutbox;
  }

  @Transactional(readOnly = true)
  public List<Map<String,Object>> list(String resource, String status, int limit, int offset) {
    String state = status == null || status.isBlank()
      ? ("reviews".equals(resource) ? "PENDING" : "PENDING_REVIEW")
      : status.toUpperCase(Locale.ROOT);
    return switch (resource) {
      case "brands" -> {
        require(state, Set.of("PENDING_REVIEW", "REJECTED", "APPROVED", "SUSPENDED"));
        yield jdbc.queryForList("""
          SELECT id,name,slug,approval_status AS "status",is_active AS active,
            submitted_by_seller_id AS "submittedBySellerId", rejection_reason AS "reason",
            created_at AS "createdAt",submitted_at AS "submittedAt"
          FROM brands WHERE approval_status=? ORDER BY created_at DESC LIMIT ? OFFSET ?
          """, state, limit, offset);
      }
      case "categories" -> {
        require(state, Set.of("PENDING_REVIEW", "REJECTED", "APPROVED", "SUSPENDED"));
        yield jdbc.queryForList("""
          SELECT id,parent_category_id AS "parentCategoryId",name,slug,approval_status AS "status",
            is_active AS active,submitted_by_seller_id AS "submittedBySellerId",
            rejection_reason AS "reason",created_at AS "createdAt",submitted_at AS "submittedAt"
          FROM categories WHERE approval_status=? ORDER BY created_at DESC LIMIT ? OFFSET ?
          """, state, limit, offset);
      }
      case "products" -> {
        require(state, Set.of("PENDING_REVIEW", "REJECTED", "APPROVED", "SUSPENDED"));
        yield jdbc.queryForList("""
          SELECT id,brand_id AS "brandId",category_id AS "categoryId",name,slug,description,
            approval_status AS "status",is_active AS active,submitted_by_seller_id AS "submittedBySellerId",
            rejection_reason AS "reason",created_at AS "createdAt",submitted_at AS "submittedAt"
          FROM products WHERE approval_status=? ORDER BY created_at DESC LIMIT ? OFFSET ?
          """, state, limit, offset);
      }
      case "listings" -> {
        require(state, Set.of("PENDING_REVIEW", "REJECTED", "APPROVED", "PAUSED", "SUSPENDED", "ARCHIVED"));
        yield jdbc.queryForList("""
          SELECT id,product_id AS "productId",seller_id AS "sellerId",title,description,
            listing_status AS "status",rejection_reason AS "reason",
            created_at AS "createdAt",submitted_at AS "submittedAt"
          FROM product_listings WHERE listing_status=? ORDER BY created_at DESC LIMIT ? OFFSET ?
          """, state, limit, offset);
      }
      case "reviews" -> {
        require(state, Set.of("PENDING", "REJECTED", "APPROVED"));
        yield jdbc.queryForList("""
          SELECT id,product_id AS "productId",listing_id AS "listingId",customer_id AS "customerId",
            order_id AS "orderId",rating,title,body,review_status AS "status",
            moderation_reason AS "reason",created_at AS "createdAt"
          FROM reviews WHERE review_status=? ORDER BY created_at DESC LIMIT ? OFFSET ?
          """, state, limit, offset);
      }
      default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown moderation resource.");
    };
  }

  @Transactional(readOnly = true)
  public Map<String,Long> pendingCounts() {
    return Map.of(
      "brands", countPending("brands", "approval_status", "PENDING_REVIEW"),
      "categories", countPending("categories", "approval_status", "PENDING_REVIEW"),
      "products", countPending("products", "approval_status", "PENDING_REVIEW"),
      "listings", countPending("product_listings", "listing_status", "PENDING_REVIEW"),
      "reviews", countPending("reviews", "review_status", "PENDING")
    );
  }

  private long countPending(String table, String statusColumn, String status) {
    Long count = jdbc.queryForObject("SELECT COUNT(*) FROM " + table + " WHERE " + statusColumn + "=?", Long.class, status);
    return count == null ? 0L : count;
  }

  public Map<String,Object> moderate(String resource, UUID id, String nextStatus, String reason, UUID actorId) {
    String status = nextStatus == null ? "" : nextStatus.toUpperCase(Locale.ROOT);
    if (!Set.of("APPROVED", "REJECTED", "SUSPENDED").contains(status)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Moderation status must be APPROVED, REJECTED, or SUSPENDED.");
    }
    if (("REJECTED".equals(status) || "SUSPENDED".equals(status)) && (reason == null || reason.isBlank())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A reason is required for rejection or suspension.");
    }
    return switch (resource) {
      case "products" -> {
        var response = products.updateApproval(id, new ProductDtos.ApprovalRequest(status, reason));
        yield Map.of("id", response.id(), "status", response.approvalStatus());
      }
      case "listings" -> {
        var response = listings.updateStatus(id, new ProductListingDtos.StatusRequest(status, reason));
        yield Map.of("id", response.id(), "status", response.listingStatus());
      }
      case "brands" -> moderateSimpleCatalog("brands", "approval_status", id, status, reason, actorId);
      case "categories" -> moderateSimpleCatalog("categories", "approval_status", id, status, reason, actorId);
      case "reviews" -> {
        if ("SUSPENDED".equals(status)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Reviews cannot be suspended.");
        yield moderateReview(id, status, reason, actorId);
      }
      default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown moderation resource.");
    };
  }

  private Map<String,Object> moderateSimpleCatalog(String table, String statusColumn, UUID id,
      String status, String reason, UUID actorId) {
    if ("categories".equals(table) && "APPROVED".equals(status)) {
      Integer parentValid = jdbc.queryForObject("""
        SELECT CASE WHEN c.parent_category_id IS NULL OR
          (p.approval_status='APPROVED' AND p.is_active=TRUE) THEN 1 ELSE 0 END
        FROM categories c LEFT JOIN categories p ON p.id=c.parent_category_id
        WHERE c.id=?
        """, Integer.class, id);
      if (parentValid == null || parentValid != 1) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
          "Parent category must be approved and active before this category can be approved.");
      }
    }
    String allowedCurrentStates = "SUSPENDED".equals(status) ? "'APPROVED'" : "'PENDING_REVIEW','REJECTED','SUSPENDED'";
    int changed = jdbc.update("UPDATE " + table + " SET " + statusColumn +
      "=?,reviewed_at=now(),reviewed_by_user_id=?,rejection_reason=?,updated_at=now() " +
      "WHERE id=? AND " + statusColumn + " IN (" + allowedCurrentStates + ")",
      status, actorId, ("REJECTED".equals(status) || "SUSPENDED".equals(status)) ? reason.trim() : null, id);
    if (changed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT,
      "Record does not exist or is not in a moderatable state.");
    Map<String,Object> result = jdbc.queryForMap("SELECT id,name,submitted_by_seller_id AS seller_id," + statusColumn + " AS status,updated_at AS \"updatedAt\" FROM " + table + " WHERE id=?", id);
    Object sellerValue = result.get("seller_id");
    if (sellerValue instanceof UUID sellerId) {
      String eventType = ("brands".equals(table) ? "brand." : "category.") + status.toLowerCase(Locale.ROOT) + ".v1";
      eventOutbox.enqueue(eventType, "brands".equals(table) ? "BRAND" : "CATEGORY", id,
        Map.of("resourceId", id, "name", String.valueOf(result.get("name")), "sellerId", sellerId, "status", status,
          "reason", ("REJECTED".equals(status) || "SUSPENDED".equals(status)) ? reason.trim() : ""),
        Map.of("type", "SELLER_MEMBERS", "sellerId", sellerId));
    }
    afterCommit(() -> { if ("brands".equals(table)) listingSearch.reindexByBrandId(id); else listingSearch.reindexByCategoryId(id); });
    result.remove("seller_id");
    return result;
  }

  private Map<String,Object> moderateReview(UUID id, String status, String reason, UUID actorId) {
    int changed = jdbc.update("""
      UPDATE reviews SET review_status=?,moderated_at=now(),moderated_by_user_id=?,
        moderation_reason=?,updated_at=now()
      WHERE id=? AND review_status IN ('PENDING','REJECTED')
      """, status, actorId, "REJECTED".equals(status) ? reason.trim() : null, id);
    if (changed == 0) throw new ResponseStatusException(HttpStatus.CONFLICT,
      "Review does not exist or is not in a moderatable state.");
    return jdbc.queryForMap("SELECT id,review_status AS status,updated_at AS \"updatedAt\" FROM reviews WHERE id=?", id);
  }

  private void afterCommit(Runnable action) {
    if (!org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
      action.run();
      return;
    }
    org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
      new org.springframework.transaction.support.TransactionSynchronization() {
        @Override public void afterCommit() { action.run(); }
      });
  }

  private void require(String value, Set<String> allowed) {
    if (!allowed.contains(value)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid moderation status.");
  }
}
