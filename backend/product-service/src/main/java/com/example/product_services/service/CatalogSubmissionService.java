package com.example.product_services.service;

import com.example.product_services.event.outbox.ProductDomainEventOutbox;

import com.example.product_services.dto.CatalogSubmissionDtos;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class CatalogSubmissionService {
  private final JdbcTemplate jdbc;
  private final SellerOwnershipGuard ownership;
  private final ProductDomainEventOutbox outbox;

  public CatalogSubmissionService(JdbcTemplate jdbc, SellerOwnershipGuard ownership,
      ProductDomainEventOutbox outbox) {
    this.jdbc = jdbc;
    this.ownership = ownership;
    this.outbox = outbox;
  }

  public Map<String, Object> submitBrand(CatalogSubmissionDtos.BrandRequest request) {
    ownership.requireSellerPermission(request.sellerId(), "product:submit");
    String name = request.name().trim();
    String slug = request.slug().trim();
    if (existsSlug("brands", slug)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Brand slug already exists.");
    }
    UUID id = UUID.randomUUID();
    try {
      jdbc.update("""
        INSERT INTO brands(id,name,slug,description,approval_status,is_active,submitted_at,
          submitted_by_seller_id,created_at,updated_at)
        VALUES (?,?,?,?, 'PENDING_REVIEW',TRUE,now(),?,now(),now())
        """, id, name, slug, request.description(), request.sellerId());
    } catch (DuplicateKeyException ex) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Brand slug already exists.", ex);
    }
    outbox.enqueue("brand.submitted.v1", "BRAND", id,
      Map.of("brandId", id, "name", name, "slug", slug, "sellerId", request.sellerId()),
      Map.of("type", "ROLE", "role", "ADMIN"));
    return jdbc.queryForMap("""
      SELECT id,name,slug,description,approval_status AS "approvalStatus",
        submitted_by_seller_id AS "submittedBySellerId",submitted_at AS "submittedAt"
      FROM brands WHERE id=?
      """, id);
  }

  public Map<String, Object> submitCategory(CatalogSubmissionDtos.CategoryRequest request) {
    ownership.requireSellerPermission(request.sellerId(), "product:submit");
    String name = request.name().trim();
    String slug = request.slug().trim();
    if (existsSlug("categories", slug)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Category slug already exists.");
    }
    UUID parentId = request.parentCategoryId();
    if (parentId != null) {
      Boolean valid = jdbc.queryForObject("""
        SELECT EXISTS(SELECT 1 FROM categories
          WHERE id=? AND approval_status='APPROVED' AND is_active=TRUE)
        """, Boolean.class, parentId);
      if (!Boolean.TRUE.equals(valid)) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
          "Parent category must be approved and active.");
      }
    }
    int order = request.displayOrder() == null ? 0 : request.displayOrder();
    if (order < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "displayOrder cannot be negative.");
    UUID id = UUID.randomUUID();
    try {
      jdbc.update("""
        INSERT INTO categories(id,parent_category_id,name,slug,description,approval_status,is_active,
          display_order,submitted_at,submitted_by_seller_id,created_at,updated_at)
        VALUES (?,?,?,?,?,'PENDING_REVIEW',TRUE,?,now(),?,now(),now())
        """, id, parentId, name, slug, request.description(), order, request.sellerId());
    } catch (DuplicateKeyException ex) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Category slug already exists.", ex);
    }
    outbox.enqueue("category.submitted.v1", "CATEGORY", id,
      Map.of("categoryId", id, "name", name, "slug", slug, "sellerId", request.sellerId()),
      Map.of("type", "ROLE", "role", "ADMIN"));
    return jdbc.queryForMap("""
      SELECT id,parent_category_id AS "parentCategoryId",name,slug,description,
        approval_status AS "approvalStatus",is_active AS active,
        submitted_by_seller_id AS "submittedBySellerId",submitted_at AS "submittedAt"
      FROM categories WHERE id=?
      """, id);
  }

  public Map<String,Object> updateBrand(UUID id, CatalogSubmissionDtos.BrandRequest request) {
    ownership.requireSellerPermission(request.sellerId(), "product:submit");
    requireEditableSubmission("brands", id, request.sellerId());
    String name = request.name().trim();
    String slug = request.slug().trim();
    if (existsSlugExcept("brands", slug, id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Brand slug already exists.");
    jdbc.update("""
      UPDATE brands SET name=?,slug=?,description=?,approval_status='PENDING_REVIEW',
        rejection_reason=NULL,submitted_at=now(),reviewed_at=NULL,reviewed_by_user_id=NULL,updated_at=now()
      WHERE id=?
      """, name, slug, request.description(), id);
    outbox.enqueue("brand.submitted.v1", "BRAND", id,
      Map.of("brandId", id, "name", name, "slug", slug, "sellerId", request.sellerId(), "resubmitted", true),
      Map.of("type", "ROLE", "role", "ADMIN"));
    return jdbc.queryForMap("SELECT id,name,slug,description,approval_status AS \"approvalStatus\",rejection_reason AS \"rejectionReason\",submitted_at AS \"submittedAt\" FROM brands WHERE id=?", id);
  }

  public Map<String,Object> updateCategory(UUID id, CatalogSubmissionDtos.CategoryRequest request) {
    ownership.requireSellerPermission(request.sellerId(), "product:submit");
    requireEditableSubmission("categories", id, request.sellerId());
    String name = request.name().trim();
    String slug = request.slug().trim();
    if (existsSlugExcept("categories", slug, id)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Category slug already exists.");
    UUID parentId = request.parentCategoryId();
    if (id.equals(parentId)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "A category cannot be its own parent.");
    if (parentId != null) {
      Boolean valid = jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM categories WHERE id=? AND approval_status='APPROVED' AND is_active=TRUE)", Boolean.class, parentId);
      if (!Boolean.TRUE.equals(valid)) throw new ResponseStatusException(HttpStatus.CONFLICT, "Parent category must be approved and active.");
    }
    int order = request.displayOrder() == null ? 0 : request.displayOrder();
    if (order < 0) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "displayOrder cannot be negative.");
    jdbc.update("""
      UPDATE categories SET parent_category_id=?,name=?,slug=?,description=?,display_order=?,
        approval_status='PENDING_REVIEW',rejection_reason=NULL,submitted_at=now(),reviewed_at=NULL,
        reviewed_by_user_id=NULL,updated_at=now() WHERE id=?
      """, parentId, name, slug, request.description(), order, id);
    outbox.enqueue("category.submitted.v1", "CATEGORY", id,
      Map.of("categoryId", id, "name", name, "slug", slug, "sellerId", request.sellerId(), "resubmitted", true),
      Map.of("type", "ROLE", "role", "ADMIN"));
    return jdbc.queryForMap("SELECT id,parent_category_id AS \"parentCategoryId\",name,slug,description,approval_status AS \"approvalStatus\",rejection_reason AS \"rejectionReason\",submitted_at AS \"submittedAt\" FROM categories WHERE id=?", id);
  }

  private void requireEditableSubmission(String table, UUID id, UUID sellerId) {
    Boolean editable = jdbc.queryForObject("SELECT EXISTS(SELECT 1 FROM " + table +
      " WHERE id=? AND submitted_by_seller_id=? AND approval_status IN ('REJECTED','SUSPENDED'))",
      Boolean.class, id, sellerId);
    if (!Boolean.TRUE.equals(editable)) throw new ResponseStatusException(HttpStatus.CONFLICT,
      "Only your rejected or suspended submissions can be edited and resubmitted.");
  }

  @Transactional(readOnly = true)
  public List<Map<String, Object>> mine() {
    List<UUID> sellerIds = ownership.activeSellerIdsWithPermission("product:submit");
    if (sellerIds.isEmpty()) return List.of();
    String placeholders = String.join(",", java.util.Collections.nCopies(sellerIds.size(), "?"));
    Object[] args = sellerIds.toArray();
    String sql = """
      SELECT id,'BRAND' AS "resourceType",name,slug,description,NULL::uuid AS "parentCategoryId",0 AS "displayOrder",approval_status AS status,
        submitted_by_seller_id AS "sellerId",rejection_reason AS "rejectionReason",
        submitted_at AS "submittedAt",reviewed_at AS "reviewedAt"
      FROM brands WHERE submitted_by_seller_id IN (%s)
      UNION ALL
      SELECT id,'CATEGORY' AS "resourceType",name,slug,description,parent_category_id AS "parentCategoryId",display_order AS "displayOrder",approval_status AS status,
        submitted_by_seller_id AS "sellerId",rejection_reason AS "rejectionReason",
        submitted_at AS "submittedAt",reviewed_at AS "reviewedAt"
      FROM categories WHERE submitted_by_seller_id IN (%s)
      ORDER BY "submittedAt" DESC
      """.formatted(placeholders, placeholders);
    Object[] combinedArgs = new Object[args.length * 2];
    System.arraycopy(args, 0, combinedArgs, 0, args.length);
    System.arraycopy(args, 0, combinedArgs, args.length, args.length);
    return jdbc.queryForList(sql, combinedArgs);
  }

  private boolean existsSlug(String table, String slug) {
    return Boolean.TRUE.equals(jdbc.queryForObject(
      "SELECT EXISTS(SELECT 1 FROM " + table + " WHERE lower(slug)=lower(?))",
      Boolean.class, slug));
  }

  private boolean existsSlugExcept(String table, String slug, UUID id) {
    return Boolean.TRUE.equals(jdbc.queryForObject(
      "SELECT EXISTS(SELECT 1 FROM " + table + " WHERE lower(slug)=lower(?) AND id<>?)",
      Boolean.class, slug, id));
  }
}
