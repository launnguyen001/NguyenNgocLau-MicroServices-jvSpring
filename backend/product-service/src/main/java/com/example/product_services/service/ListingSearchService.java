package com.example.product_services.service;

import com.example.product_services.document.SkuSpecificationDocument;
import com.example.product_services.repository.SkuSpecificationRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import java.util.stream.StreamSupport;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.databind.JsonNode;

@Service
public class ListingSearchService {

  private static final Logger log = LoggerFactory.getLogger(ListingSearchService.class);
  private final RestClient client;
  private final JdbcTemplate jdbc;
  private final SkuSpecificationRepository specifications;
  private final PostgresListingSearchFallback postgresFallback;
  private final String index;
  private final long circuitOpenMillis;
  private final AtomicLong retryOpenSearchAtNanos = new AtomicLong();
  private final AtomicBoolean openSearchProbeInProgress = new AtomicBoolean();

  public ListingSearchService(
    RestClient openSearchRestClient,
    JdbcTemplate jdbc,
    SkuSpecificationRepository specifications,
    PostgresListingSearchFallback postgresFallback,
    @Value("${opensearch.listing-index:listings-v1}") String index,
    @Value("${opensearch.circuit-open-ms:10000}") long circuitOpenMillis
  ) {
    this.client = openSearchRestClient;
    this.jdbc = jdbc;
    this.specifications = specifications;
    this.postgresFallback = postgresFallback;
    this.index = index;
    this.circuitOpenMillis = circuitOpenMillis;
  }

  public void ensureIndex() {
    boolean exists = true;
    try {
      client.head().uri("/{index}", index).retrieve().toBodilessEntity();
    } catch (RestClientResponseException ex) {
      if (ex.getStatusCode().value() != 404) throw ex;
      exists = false;
    }
    Map<String, Object> mappings = Map.of(
      "properties", Map.ofEntries(
        Map.entry("listingId", Map.of("type", "keyword")),
        Map.entry("productId", Map.of("type", "keyword")),
        Map.entry("sellerId", Map.of("type", "keyword")),
        Map.entry("sellerSlug", Map.of("type", "keyword")),
        Map.entry("sellerName", Map.of("type", "text", "fields", Map.of("keyword", Map.of("type", "keyword")))),
        Map.entry("productName", Map.of("type", "text", "fields", Map.of("keyword", Map.of("type", "keyword")))),
        Map.entry("productSlug", Map.of("type", "keyword")),
        Map.entry("title", Map.of("type", "text", "fields", Map.of("keyword", Map.of("type", "keyword")))),
        Map.entry("description", Map.of("type", "text")),
        Map.entry("brandId", Map.of("type", "keyword")),
        Map.entry("brandName", Map.of("type", "text", "fields", Map.of("keyword", Map.of("type", "keyword")))),
        Map.entry("categoryId", Map.of("type", "keyword")),
        Map.entry("categoryName", Map.of("type", "text", "fields", Map.of("keyword", Map.of("type", "keyword")))),
        Map.entry("listingStatus", Map.of("type", "keyword")),
        Map.entry("createdAt", Map.of("type", "date")),
        Map.entry("updatedAt", Map.of("type", "date")),
        Map.entry("media", Map.of("type", "object", "enabled", false)),
        Map.entry("skus", Map.of("type", "object", "dynamic", true)),
        Map.entry("skuAttributeText", Map.of("type", "text")),
        Map.entry("priceMinByCurrency", Map.of("type", "object", "dynamic", true)),
        Map.entry("priceMaxByCurrency", Map.of("type", "object", "dynamic", true)),
        Map.entry("currencies", Map.of("type", "keyword"))
      )
    );
    if (exists) {
      client.put().uri("/{index}/_mapping", index).body(mappings)
        .retrieve().toBodilessEntity();
    } else {
      client.put().uri("/{index}", index).body(Map.of("mappings", mappings))
        .retrieve().toBodilessEntity();
      log.info("Created OpenSearch index {}", index);
    }
  }

  public void index(UUID listingId) {
    try {
      List<Map<String, Object>> rows = jdbc.queryForList("""
        SELECT l.id AS listing_id, l.product_id, l.seller_id,
               l.seller_display_name, l.seller_slug, l.title AS listing_title,
               l.description AS listing_description, l.listing_status,
               l.created_at, l.updated_at,
               p.name AS product_name, p.slug AS product_slug,
               p.description AS product_description,
               b.id AS brand_id, b.name AS brand_name,
               c.id AS category_id, c.name AS category_name,
               s.id AS sku_id, s.seller_sku, s.price, s.currency, s.sku_status,
               m.media_url, m.thumbnail_url, m.media_type, m.is_primary, m.display_order
          FROM product_listings l
          JOIN products p ON p.id = l.product_id
          JOIN brands b ON b.id = p.brand_id
          JOIN categories c ON c.id = p.category_id
          LEFT JOIN skus s ON s.listing_id = l.id
          LEFT JOIN listing_media m ON m.listing_id = l.id
         WHERE l.id = ?
           AND l.listing_status = 'APPROVED'
           AND p.approval_status = 'APPROVED' AND p.is_active = TRUE
           AND b.approval_status = 'APPROVED' AND b.is_active = TRUE
           AND c.approval_status = 'APPROVED' AND c.is_active = TRUE
           AND EXISTS (SELECT 1 FROM skus active_sku WHERE active_sku.listing_id = l.id AND active_sku.sku_status = 'ACTIVE')
         ORDER BY m.is_primary DESC NULLS LAST, m.display_order ASC NULLS LAST
        """, listingId);
      if (rows.isEmpty()) {
        delete(listingId);
        return;
      }

      Map<String, Object> first = rows.get(0);
      List<Map<String, Object>> skuDocs = new ArrayList<>();
      List<String> searchableSkuAttributes = new ArrayList<>();
      List<Map<String, Object>> mediaDocs = new ArrayList<>();
      Map<String, BigDecimal> minByCurrency = new HashMap<>();
      Map<String, BigDecimal> maxByCurrency = new HashMap<>();
      Set<String> seenSkus = new HashSet<>();
      Set<String> seenMedia = new HashSet<>();

      for (Map<String, Object> row : rows) {
        Object skuIdValue = row.get("sku_id");
        if (skuIdValue != null) {
          String skuId = skuIdValue.toString();
          if (seenSkus.add(skuId) && "ACTIVE".equals(row.get("sku_status"))) {
            Map<String, Object> sku = new LinkedHashMap<>();
            sku.put("id", skuId);
            sku.put("sellerSku", row.get("seller_sku"));
            sku.put("price", row.get("price"));
            sku.put("currency", row.get("currency"));
            SkuSpecificationDocument spec = specifications.findById(skuId).orElse(null);
            if (spec != null) {
              sku.put("attributes", spec.getAttributes());
              appendSearchableText(spec.getAttributes(), searchableSkuAttributes);
            }
            skuDocs.add(sku);

            String currency = Objects.toString(row.get("currency"), "").trim();
            BigDecimal price = (BigDecimal) row.get("price");
            if (!currency.isBlank() && price != null) {
              minByCurrency.merge(currency, price, BigDecimal::min);
              maxByCurrency.merge(currency, price, BigDecimal::max);
            }
          }
        }
        Object mediaUrl = row.get("media_url");
        if (mediaUrl != null && seenMedia.add(mediaUrl.toString())) {
          Map<String, Object> media = new LinkedHashMap<>();
          media.put("url", mediaUrl);
          media.put("thumbnailUrl", row.get("thumbnail_url"));
          media.put("type", row.get("media_type"));
          media.put("primary", row.get("is_primary"));
          media.put("displayOrder", row.get("display_order"));
          mediaDocs.add(media);
        }
      }

      Map<String, Object> document = new LinkedHashMap<>();
      document.put("listingId", listingId.toString());
      document.put("productId", first.get("product_id").toString());
      document.put("sellerId", first.get("seller_id").toString());
      document.put("sellerName", Objects.toString(first.get("seller_display_name"), first.get("seller_id").toString()));
      document.put("sellerSlug", first.get("seller_slug"));
      document.put("productName", first.get("product_name"));
      document.put("productSlug", first.get("product_slug"));
      document.put("title", first.get("listing_title") == null ? first.get("product_name") : first.get("listing_title"));
      document.put("description", joinText(first.get("listing_description"), first.get("product_description")));
      document.put("brandId", first.get("brand_id").toString());
      document.put("brandName", first.get("brand_name"));
      document.put("categoryId", first.get("category_id").toString());
      document.put("categoryName", first.get("category_name"));
      document.put("listingStatus", first.get("listing_status"));
      document.put("createdAt", first.get("created_at"));
      document.put("updatedAt", first.get("updated_at"));
      document.put("skus", skuDocs);
      document.put("skuAttributeText", String.join(" ", searchableSkuAttributes));
      document.put("media", mediaDocs);
      document.put("priceMinByCurrency", minByCurrency);
      document.put("priceMaxByCurrency", maxByCurrency);
      document.put("currencies", new ArrayList<>(minByCurrency.keySet()));

      client.put().uri("/{index}/_doc/{id}", index, listingId)
        .body(document).retrieve().toBodilessEntity();
    } catch (RuntimeException ex) {
      log.warn("Could not index listing {} in OpenSearch; scheduled reconciliation will retry", listingId, ex);
    }
  }

  private void appendSearchableText(Object value, List<String> output) {
    if (value instanceof Map<?, ?> map) {
      map.forEach((key, nested) -> {
        if (key != null) output.add(key.toString());
        appendSearchableText(nested, output);
      });
    } else if (value instanceof Iterable<?> values) {
      values.forEach(item -> appendSearchableText(item, output));
    } else if (value != null) {
      output.add(value.toString());
    }
  }

  public void delete(UUID listingId) {
    try {
      client.delete().uri("/{index}/_doc/{id}", index, listingId)
        .retrieve().toBodilessEntity();
    } catch (RestClientResponseException ex) {
      if (ex.getStatusCode().value() != 404) {
        log.warn("Could not delete listing {} from OpenSearch", listingId, ex);
      }
    } catch (RuntimeException ex) {
      log.warn("Could not delete listing {} from OpenSearch", listingId, ex);
    }
  }

  public SearchResult search(
    String q, UUID brandId, UUID categoryId, UUID sellerId,
    BigDecimal minPrice, BigDecimal maxPrice, String currency,
    String sort, int page, int size
  ) {
    return search(q, brandId, categoryId, sellerId, minPrice, maxPrice, null, currency, sort, page, size);
  }

  public SearchResult search(
    String q, UUID brandId, UUID categoryId, UUID sellerId,
    BigDecimal minPrice, BigDecimal maxPrice, Boolean onSale, String currency,
    String sort, int page, int size
  ) {
    long now = System.nanoTime();
    long retryAt = retryOpenSearchAtNanos.get();
    if (now < retryAt) {
      return fallbackSearch(q, brandId, categoryId, sellerId, minPrice, maxPrice, onSale, currency, sort, page, size);
    }
    // Serialize only the half-open health probe. While the circuit is closed,
    // independent searches (for example results + facets) should both use OpenSearch.
    boolean halfOpenProbe = retryAt > 0;
    if (halfOpenProbe && !openSearchProbeInProgress.compareAndSet(false, true)) {
      return fallbackSearch(q, brandId, categoryId, sellerId, minPrice, maxPrice, onSale, currency, sort, page, size);
    }

    try {
      List<Map<String, Object>> filters = new ArrayList<>();
      filters.add(Map.of("term", Map.of("listingStatus", "APPROVED")));
      if (brandId != null) filters.add(Map.of("term", Map.of("brandId", brandId.toString())));
      if (categoryId != null) filters.add(Map.of("term", Map.of("categoryId", categoryId.toString())));
      if (sellerId != null) filters.add(Map.of("term", Map.of("sellerId", sellerId.toString())));
      String currencyCode = currency.toUpperCase(Locale.ROOT);
      if (minPrice != null) filters.add(Map.of("range", Map.of(
        "priceMaxByCurrency." + currencyCode, Map.of("gte", minPrice)
      )));
      if (maxPrice != null) filters.add(Map.of("range", Map.of(
        "priceMinByCurrency." + currencyCode, Map.of("lte", maxPrice)
      )));
      // "Đang giảm giá": no explicit discount field in schema; use price spread (min < max) as a best-effort signal.
      if (Boolean.TRUE.equals(onSale)) {
        filters.add(Map.of("script", Map.of("script", Map.of(
          "lang", "painless",
          "source", "def f=params.f; def minK=f+'.'+params.c; def maxK='priceMaxByCurrency.'+params.c; if(!doc.containsKey(minK)||!doc.containsKey(maxK)||doc[minK].size()==0||doc[maxK].size()==0) return false; return doc[maxK].value > doc[minK].value;",
          "params", Map.of("f", "priceMinByCurrency", "c", currencyCode)
        ))));
      }

      Map<String, Object> query = q == null || q.isBlank()
        ? Map.of("match_all", Map.of())
        : Map.of("multi_match", Map.of(
            "query", q.trim(),
            "fields", List.of("title^4", "productName^3", "brandName^2", "categoryName", "description", "sellerName", "skus.sellerSku", "skuAttributeText"),
            "type", "best_fields", "operator", "and", "fuzziness", "AUTO:2,6"
          ));

      Map<String, Object> body = new LinkedHashMap<>();
      body.put("from", page * size);
      body.put("size", size);
      body.put("query", Map.of("bool", Map.of("must", List.of(query), "filter", filters)));
      body.put("track_total_hits", true);
      body.put("aggs", Map.of(
        "brands", Map.of("terms", Map.of("field", "brandId", "size", 30)),
        "categories", Map.of("terms", Map.of("field", "categoryId", "size", 30)),
        "sellers", Map.of("terms", Map.of("field", "sellerId", "size", 30))
      ));
      body.put("sort", sortClause(sort, currency));

      JsonNode result = client.post().uri("/{index}/_search", index)
        .body(body).retrieve().body(JsonNode.class);
      JsonNode hits = result == null ? null : result.path("hits");
      long total = hits == null ? 0 : hits.path("total").path("value").asLong();
      List<JsonNode> items = new ArrayList<>();
      if (hits != null && hits.path("hits").isArray()) {
        hits.path("hits").forEach(hit -> items.add(hit.path("_source")));
      }
      JsonNode aggregations = result == null ? null : result.path("aggregations");
      retryOpenSearchAtNanos.set(0);
      return new SearchResult(items, total, page, size, aggregations, "OPENSEARCH", false);
    } catch (RestClientException ex) {
      if (!isOpenSearchUnavailable(ex)) throw ex;
      retryOpenSearchAtNanos.set(
        System.nanoTime() + TimeUnit.MILLISECONDS.toNanos(circuitOpenMillis)
      );
      log.warn("OpenSearch unavailable; opening search circuit for {} ms and using PostgreSQL", circuitOpenMillis, ex);
      return fallbackSearch(q, brandId, categoryId, sellerId, minPrice, maxPrice, onSale, currency, sort, page, size);
    } finally {
      if (halfOpenProbe) openSearchProbeInProgress.set(false);
    }
  }

  private SearchResult fallbackSearch(
    String q, UUID brandId, UUID categoryId, UUID sellerId,
    BigDecimal minPrice, BigDecimal maxPrice, Boolean onSale, String currency,
    String sort, int page, int size
  ) {
    return postgresFallback.search(
      q, brandId, categoryId, sellerId, minPrice, maxPrice, onSale,
      currency, sort, page, size
    );
  }

  private boolean isOpenSearchUnavailable(RestClientException exception) {
    if (exception instanceof ResourceAccessException) return true;
    if (exception instanceof RestClientResponseException response) {
      int status = response.getStatusCode().value();
      return status >= 500 || status == 429 || status == 408 || status == 404;
    }
    return false;
  }

  private List<Map<String, Object>> sortClause(String sort, String currency) {
    String selected = sort == null || sort.isBlank() ? "relevance" : sort;
    return switch (selected) {
      case "price_asc" -> List.of(Map.of("priceMinByCurrency." + currency.toUpperCase(Locale.ROOT), Map.of("order", "asc", "missing", "_last")));
      case "price_desc" -> List.of(Map.of("priceMinByCurrency." + currency.toUpperCase(Locale.ROOT), Map.of("order", "desc", "missing", "_last")));
      case "newest" -> List.of(Map.of("createdAt", Map.of("order", "desc")));
      case "updated" -> List.of(Map.of("updatedAt", Map.of("order", "desc")));
      case "relevance" -> List.of(Map.of("_score", Map.of("order", "desc")));
      default -> throw new IllegalArgumentException("Unsupported sort: " + selected);
    };
  }

  @Scheduled(
    fixedDelayString = "${opensearch.listing-reconcile-delay-ms:60000}",
    initialDelayString = "${opensearch.listing-reconcile-delay-ms:60000}"
  )
  public void reconcile() {
    try {
      ensureIndex();
      List<UUID> ids = jdbc.query(
        "SELECT id FROM product_listings",
        (rs, rowNum) -> rs.getObject(1, UUID.class)
      );
      Set<String> currentIds = ids.stream().map(UUID::toString).collect(Collectors.toSet());
      ids.forEach(this::index);
      JsonNode response = client.post().uri("/{index}/_search", index)
        .body(Map.of("size", 10000, "_source", false, "query", Map.of("match_all", Map.of())))
        .retrieve().body(JsonNode.class);
      JsonNode hits = response == null ? null : response.path("hits").path("hits");
      if (hits != null && hits.isArray()) {
        hits.forEach(hit -> {
          String indexedId = hit.path("_id").asString();
          if (!currentIds.contains(indexedId)) delete(UUID.fromString(indexedId));
        });
      }
    } catch (RuntimeException ex) {
      log.warn("Listing index reconciliation failed; it will retry on the next schedule", ex);
    }
  }

  @org.springframework.context.event.EventListener(ApplicationReadyEvent.class)
  public void initializeIndex() {
    reconcile();
  }

  public void reindexByProductId(UUID productId) {
    List<UUID> ids = jdbc.query(
      "SELECT id FROM product_listings WHERE product_id = ?",
      (rs, rowNum) -> rs.getObject(1, UUID.class), productId);
    ids.forEach(this::index);
  }

  public void reindexByBrandId(UUID brandId) {
    List<UUID> ids = jdbc.query("""
      SELECT l.id FROM product_listings l
      JOIN products p ON p.id=l.product_id
      WHERE p.brand_id=?
      """, (rs, rowNum) -> rs.getObject(1, UUID.class), brandId);
    ids.forEach(this::index);
  }

  public void reindexByCategoryId(UUID categoryId) {
    List<UUID> ids = jdbc.query("""
      SELECT l.id FROM product_listings l
      JOIN products p ON p.id=l.product_id
      WHERE p.category_id=?
      """, (rs, rowNum) -> rs.getObject(1, UUID.class), categoryId);
    ids.forEach(this::index);
  }

  private String joinText(Object a, Object b) {
    return StreamSupport.stream(
      Arrays.asList(a, b).spliterator(), false
    ).filter(Objects::nonNull).map(Object::toString)
      .filter(s -> !s.isBlank()).collect(Collectors.joining(" "));
  }

  public record SearchResult(
    List<JsonNode> items, long total, int page, int size,
    JsonNode aggregations, String searchMode, boolean degraded
  ) {}
}
