package com.example.product_services.service;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/** Reduced-capability search used when OpenSearch is unavailable. */
@Service
public class PostgresListingSearchFallback {
  private static final String FROM_AND_JOINS = """
    FROM product_listings l
    JOIN products p ON p.id = l.product_id
    JOIN brands b ON b.id = p.brand_id
    JOIN categories c ON c.id = p.category_id
    """;

  private final NamedParameterJdbcTemplate jdbc;
  private final ObjectMapper mapper;

  public PostgresListingSearchFallback(NamedParameterJdbcTemplate jdbc, ObjectMapper mapper) {
    this.jdbc = jdbc;
    this.mapper = mapper;
  }

  public ListingSearchService.SearchResult search(
    String query, UUID brandId, UUID categoryId, UUID sellerId,
    BigDecimal minPrice, BigDecimal maxPrice, String currency,
    String sort, int page, int size
  ) {
    return search(query, brandId, categoryId, sellerId, minPrice, maxPrice, null, currency, sort, page, size);
  }

  public ListingSearchService.SearchResult search(
    String query, UUID brandId, UUID categoryId, UUID sellerId,
    BigDecimal minPrice, BigDecimal maxPrice, Boolean onSale, String currency,
    String sort, int page, int size
  ) {
    MapSqlParameterSource parameters = new MapSqlParameterSource()
      .addValue("currency", currency.toUpperCase(Locale.ROOT));
    String where = whereClause(
      query, brandId, categoryId, sellerId, minPrice, maxPrice, onSale, parameters
    );

    long total = Objects.requireNonNull(jdbc.queryForObject(
      "SELECT COUNT(*) " + FROM_AND_JOINS + where, parameters, Long.class
    ));

    String sql = """
      SELECT
        l.id AS listing_id, p.id AS product_id, l.seller_id,
        COALESCE(l.seller_display_name, l.seller_id::text) AS seller_name,
        l.seller_slug, p.name AS product_name, p.slug AS product_slug,
        COALESCE(l.title, p.name) AS title,
        concat_ws(' ', l.description, p.description) AS description,
        b.id AS brand_id, b.name AS brand_name,
        c.id AS category_id, c.name AS category_name,
        l.listing_status,
        to_char(l.created_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"') AS created_at,
        to_char(l.updated_at AT TIME ZONE 'UTC', 'YYYY-MM-DD"T"HH24:MI:SS.US"Z"') AS updated_at,
        COALESCE((
          SELECT jsonb_agg(jsonb_build_object(
            'id', s.id, 'sellerSku', s.seller_sku, 'price', s.price, 'currency', s.currency
          ) ORDER BY s.created_at)
          FROM skus s WHERE s.listing_id = l.id AND s.sku_status = 'ACTIVE'
        ), '[]'::jsonb)::text AS skus_json,
        COALESCE((
          SELECT jsonb_agg(jsonb_build_object(
            'url', m.media_url, 'thumbnailUrl', m.thumbnail_url,
            'type', m.media_type, 'primary', m.is_primary, 'displayOrder', m.display_order
          ) ORDER BY m.is_primary DESC, m.display_order ASC)
          FROM listing_media m WHERE m.listing_id = l.id
        ), '[]'::jsonb)::text AS media_json,
        COALESCE((
          SELECT jsonb_object_agg(price_by_currency.currency, price_by_currency.min_price)
          FROM (
            SELECT s.currency, MIN(s.price) AS min_price
            FROM skus s WHERE s.listing_id = l.id AND s.sku_status = 'ACTIVE'
            GROUP BY s.currency
          ) price_by_currency
        ), '{}'::jsonb)::text AS price_min_json,
        COALESCE((
          SELECT jsonb_object_agg(price_by_currency.currency, price_by_currency.max_price)
          FROM (
            SELECT s.currency, MAX(s.price) AS max_price
            FROM skus s WHERE s.listing_id = l.id AND s.sku_status = 'ACTIVE'
            GROUP BY s.currency
          ) price_by_currency
        ), '{}'::jsonb)::text AS price_max_json,
        COALESCE((
          SELECT jsonb_agg(currency_by_listing.currency)
          FROM (
            SELECT DISTINCT s.currency
            FROM skus s WHERE s.listing_id = l.id AND s.sku_status = 'ACTIVE'
          ) currency_by_listing
        ), '[]'::jsonb)::text AS currencies_json
      """ + FROM_AND_JOINS + where + orderByClause(sort, query) + """
      LIMIT :limit OFFSET :offset
      """;

    parameters.addValue("limit", size).addValue("offset", (long) page * size);
    List<JsonNode> items = jdbc.queryForList(sql, parameters).stream()
      .map(this::toSearchDocument).toList();

    return new ListingSearchService.SearchResult(
      items, total, page, size, buildAggregations(where, parameters),
      "DATABASE_FALLBACK", true
    );
  }

  private String whereClause(
    String query, UUID brandId, UUID categoryId, UUID sellerId,
    BigDecimal minPrice, BigDecimal maxPrice, Boolean onSale, MapSqlParameterSource parameters
  ) {
    StringBuilder where = new StringBuilder("""
      WHERE l.listing_status = 'APPROVED'
        AND p.approval_status = 'APPROVED' AND p.is_active = TRUE
        AND b.approval_status = 'APPROVED' AND b.is_active = TRUE
        AND c.approval_status = 'APPROVED' AND c.is_active = TRUE
        AND EXISTS (
          SELECT 1 FROM skus active_sku
          WHERE active_sku.listing_id = l.id AND active_sku.sku_status = 'ACTIVE'
        )
      """);

    if (query != null && !query.isBlank()) {
      where.append("""
        AND (
          concat_ws(' ', l.title, l.description, p.name, p.slug, p.description,
            b.name, c.name, l.seller_display_name, l.seller_slug) ILIKE :search_pattern
          OR EXISTS (
            SELECT 1 FROM skus search_sku
            WHERE search_sku.listing_id = l.id
              AND search_sku.sku_status = 'ACTIVE'
              AND search_sku.seller_sku ILIKE :search_pattern
          )
        )
        """);
      parameters.addValue("search_pattern", "%" + query.trim() + "%");
      parameters.addValue("exact_query", query.trim().toLowerCase(Locale.ROOT));
      parameters.addValue("prefix_query", query.trim().toLowerCase(Locale.ROOT) + "%");
    }
    if (brandId != null) {
      where.append(" AND b.id = :brand_id");
      parameters.addValue("brand_id", brandId);
    }
    if (categoryId != null) {
      where.append(" AND c.id = :category_id");
      parameters.addValue("category_id", categoryId);
    }
    if (sellerId != null) {
      where.append(" AND l.seller_id = :seller_id");
      parameters.addValue("seller_id", sellerId);
    }
    if (minPrice != null) {
      where.append("""
        AND EXISTS (
          SELECT 1 FROM skus min_price_sku
          WHERE min_price_sku.listing_id = l.id
            AND min_price_sku.sku_status = 'ACTIVE'
            AND min_price_sku.currency = :currency
          GROUP BY min_price_sku.listing_id
          HAVING MAX(min_price_sku.price) >= :min_price
        )
        """);
      parameters.addValue("min_price", minPrice);
    }
    if (maxPrice != null) {
      where.append("""
        AND EXISTS (
          SELECT 1 FROM skus max_price_sku
          WHERE max_price_sku.listing_id = l.id
            AND max_price_sku.sku_status = 'ACTIVE'
            AND max_price_sku.currency = :currency
          GROUP BY max_price_sku.listing_id
          HAVING MIN(max_price_sku.price) <= :max_price
        )
        """);
      parameters.addValue("max_price", maxPrice);
    }
    if (Boolean.TRUE.equals(onSale)) {
      where.append("""
        AND EXISTS (
          SELECT 1 FROM skus sale_sku
          WHERE sale_sku.listing_id = l.id
            AND sale_sku.sku_status = 'ACTIVE'
            AND sale_sku.currency = :currency
          GROUP BY sale_sku.listing_id
          HAVING MIN(sale_sku.price) < MAX(sale_sku.price)
        )
        """);
    }
    return where.toString();
  }

  private String orderByClause(String sort, String query) {
    return switch (sort) {
      case "price_asc" -> """
        ORDER BY (SELECT MIN(s.price) FROM skus s
          WHERE s.listing_id = l.id AND s.sku_status = 'ACTIVE'
            AND s.currency = :currency) ASC NULLS LAST, l.created_at DESC
        """;
      case "price_desc" -> """
        ORDER BY (SELECT MIN(s.price) FROM skus s
          WHERE s.listing_id = l.id AND s.sku_status = 'ACTIVE'
            AND s.currency = :currency) DESC NULLS LAST, l.created_at DESC
        """;
      case "newest" -> " ORDER BY l.created_at DESC";
      case "updated" -> " ORDER BY l.updated_at DESC";
      case "relevance" -> query == null || query.isBlank()
        ? " ORDER BY l.created_at DESC"
        : """
          ORDER BY CASE
            WHEN lower(COALESCE(l.title, p.name)) = :exact_query THEN 0
            WHEN lower(COALESCE(l.title, p.name)) LIKE :prefix_query THEN 1
            WHEN lower(p.name) = :exact_query THEN 2
            WHEN lower(p.name) LIKE :prefix_query THEN 3
            ELSE 4
          END, l.updated_at DESC
          """;
      default -> throw new IllegalArgumentException("Unsupported sort: " + sort);
    };
  }

  private JsonNode buildAggregations(String where, MapSqlParameterSource parameters) {
    Map<String, Object> result = new LinkedHashMap<>();
    result.put("brands", aggregationBuckets("b.id", where, parameters));
    result.put("categories", aggregationBuckets("c.id", where, parameters));
    result.put("sellers", aggregationBuckets("l.seller_id", where, parameters));
    return mapper.valueToTree(result);
  }

  private Map<String, Object> aggregationBuckets(
    String field, String where, MapSqlParameterSource parameters
  ) {
    String sql = "SELECT " + field + " AS key, COUNT(*) AS doc_count "
      + FROM_AND_JOINS + where + " GROUP BY " + field
      + " ORDER BY doc_count DESC LIMIT 30";
    List<Map<String, Object>> buckets = jdbc.queryForList(sql, parameters).stream()
      .map(row -> Map.<String, Object>of(
        "key", Objects.toString(row.get("key")),
        "doc_count", ((Number) row.get("doc_count")).longValue()
      )).toList();
    return Map.of("buckets", buckets);
  }

  private JsonNode toSearchDocument(Map<String, Object> row) {
    Map<String, Object> document = new LinkedHashMap<>();
    document.put("listingId", Objects.toString(row.get("listing_id")));
    document.put("productId", Objects.toString(row.get("product_id")));
    document.put("sellerId", Objects.toString(row.get("seller_id")));
    document.put("sellerName", row.get("seller_name"));
    document.put("sellerSlug", row.get("seller_slug"));
    document.put("productName", row.get("product_name"));
    document.put("productSlug", row.get("product_slug"));
    document.put("title", row.get("title"));
    document.put("description", row.get("description"));
    document.put("brandId", Objects.toString(row.get("brand_id")));
    document.put("brandName", row.get("brand_name"));
    document.put("categoryId", Objects.toString(row.get("category_id")));
    document.put("categoryName", row.get("category_name"));
    document.put("listingStatus", row.get("listing_status"));
    document.put("createdAt", row.get("created_at"));
    document.put("updatedAt", row.get("updated_at"));
    document.put("skuAttributeText", "");
    document.put("skus", readJson(row.get("skus_json")));
    document.put("media", readJson(row.get("media_json")));
    document.put("priceMinByCurrency", readJson(row.get("price_min_json")));
    document.put("priceMaxByCurrency", readJson(row.get("price_max_json")));
    document.put("currencies", readJson(row.get("currencies_json")));
    return mapper.valueToTree(document);
  }

  private JsonNode readJson(Object value) {
    try {
      return mapper.readTree(Objects.toString(value, "[]"));
    } catch (Exception ex) {
      throw new IllegalStateException("Could not map PostgreSQL fallback search document", ex);
    }
  }
}
