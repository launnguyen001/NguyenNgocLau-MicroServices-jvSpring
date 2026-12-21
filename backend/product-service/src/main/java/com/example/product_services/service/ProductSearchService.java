package com.example.product_services.service;

import com.example.product_services.dto.ProductDtos;
import com.example.product_services.repository.ProductRepository;
import tools.jackson.databind.JsonNode;
import java.util.Map;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ProductSearchService {

  private static final Logger log = LoggerFactory.getLogger(ProductSearchService.class);
  private final RestClient client;
  private final String index;
  private final ProductRepository products;

  public ProductSearchService(
    RestClient openSearchRestClient,
    @Value("${opensearch.index}") String index,
    ProductRepository products
  ) {
    this.client = openSearchRestClient;
    this.index = index;
    this.products = products;
  }

  public void index(ProductDtos.Response product) {
    try {
      client.put()
        .uri("/{index}/_doc/{id}", index, product.id())
        .body(product)
        .retrieve()
        .toBodilessEntity();
    } catch (RuntimeException e) {
      // PostgreSQL commits independently; a failed derived-index update must not undo it.
      log.warn("Could not index product {} in OpenSearch", product.id(), e);
    }
  }

  public void delete(UUID id) {
    try {
      client.delete()
        .uri("/{index}/_doc/{id}", index, id)
        .retrieve()
        .toBodilessEntity();
    } catch (RestClientResponseException e) {
      if (e.getStatusCode().value() != 404) {
        log.warn("Could not remove product {} from OpenSearch", id, e);
      }
    } catch (RuntimeException e) {
      log.warn("Could not remove product {} from OpenSearch", id, e);
    }
  }

  public void reconcile(Collection<ProductDtos.Response> currentProducts) {
    try {
      Set<String> currentIds = new HashSet<>();
      for (ProductDtos.Response product : currentProducts) {
        currentIds.add(product.id().toString());
        index(product);
      }
      JsonNode response = client.post().uri("/{index}/_search", index)
        .body(Map.of("size", 10000, "_source", false, "query", Map.of("match_all", Map.of())))
        .retrieve().body(JsonNode.class);
      JsonNode hits = response == null ? null : response.path("hits").path("hits");
      if (hits != null && hits.isArray()) {
        hits.forEach(hit -> {
          String id = hit.path("_id").asString();
          if (!currentIds.contains(id)) {
            try {
              client.delete().uri("/{index}/_doc/{id}", index, id)
                .retrieve().toBodilessEntity();
            } catch (RestClientResponseException ex) {
              if (ex.getStatusCode().value() != 404) {
                log.warn("Could not remove stale product {} during reconciliation", id, ex);
              }
            }
          }
        });
      }
    } catch (RuntimeException ex) {
      log.warn("Product index reconciliation failed; it will retry on the next schedule", ex);
    }
  }

  public Page<ProductDtos.Response> search(String query, int page, int size, boolean administrator) {
    try {
      Map<String, Object> textQuery = Map.of("multi_match", Map.of(
        "query", query,
        "fields", new String[] { "name^3", "slug^2", "description" },
        "type", "best_fields",
        "operator", "and",
        "fuzziness", "AUTO:2,6"
      ));
      JsonNode result = client.post()
        .uri("/{index}/_search", index)
        .body(Map.of("from", 0, "size", 10000, "track_total_hits", true, "query", textQuery))
        .retrieve()
        .body(JsonNode.class);

      JsonNode hits = result == null ? null : result.path("hits");
      var matches = new java.util.ArrayList<ProductDtos.Response>();
      if (hits != null && hits.path("hits").isArray()) {
        hits.path("hits").forEach(hit -> {
          JsonNode source = hit.path("_source");
          matches.add(new ProductDtos.Response(
            UUID.fromString(source.path("id").asString()),
            UUID.fromString(source.path("brandId").asString()),
            UUID.fromString(source.path("categoryId").asString()),
            source.path("name").asString(),
            source.path("slug").asString(),
            source.path("description").isNull() ? null : source.path("description").asString(),
            source.path("approvalStatus").asString(),
            source.path("active").asBoolean(false),
            source.hasNonNull("submittedBySellerId")
              ? UUID.fromString(source.path("submittedBySellerId").asString())
              : null,
            source.hasNonNull("rejectionReason") ? source.path("rejectionReason").asString() : null,
            java.time.Instant.parse(source.path("createdAt").asString()),
            java.time.Instant.parse(source.path("updatedAt").asString())
          ));
        });
      }

      if (!administrator && !matches.isEmpty()) {
        Set<UUID> publicIds = new HashSet<>(products.findPublicProductIdsByIdIn(
          matches.stream().map(ProductDtos.Response::id).toList()));
        matches.removeIf(product -> !publicIds.contains(product.id()));
      }
      int from = Math.min(Math.multiplyExact(page, size), matches.size());
      int to = Math.min(from + size, matches.size());
      return new PageImpl<>(matches.subList(from, to), PageRequest.of(page, size), matches.size());
    } catch (RuntimeException e) {
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Product search is unavailable", e);
    }
  }
}
