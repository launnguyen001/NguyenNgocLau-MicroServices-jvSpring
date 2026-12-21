package com.example.shipping_service.client;

import com.example.shipping_service.dto.ShippingQuoteDtos;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.text.Normalizer;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.server.ResponseStatusException;

@Component
public class CarrierQuoteClient {
  private static final long INTERNAL_BASE_FEE = 20_000L;
  private static final long INTERNAL_EXTRA_KG_FEE = 5_000L;
  private static final long INTERNAL_INTER_PROVINCE_FEE = 15_000L;

  private final RestClient http;
  private final ObjectMapper json;
  private final String ghnUrl, ghnToken, ghnShopId;
  private final Map<String, JsonNode> ghnProvinces = new ConcurrentHashMap<>();
  private final Map<Integer, JsonNode> ghnWards = new ConcurrentHashMap<>();

  public CarrierQuoteClient(RestClient.Builder builder, ObjectMapper json,
    @Value("${services.ghn.base-url}") String ghnUrl,
    @Value("${services.ghn.token}") String ghnToken,
    @Value("${services.ghn.shop-id}") String ghnShopId) {
    this.http = builder.clone().build();
    this.json = json;
    this.ghnUrl = ghnUrl;
    this.ghnToken = ghnToken;
    this.ghnShopId = ghnShopId;
  }

  public QuoteResult quote(ShippingQuoteDtos.Request r) {
    return switch (r.provider()) {
      case "GHN" -> quoteGhnWithFallback(r);
      default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unsupported carrier.");
    };
  }

  private QuoteResult quoteGhnWithFallback(ShippingQuoteDtos.Request request) {
    try {
      return ghn(request);
    } catch (ResponseStatusException ex) {
      if (ex.getStatusCode().is4xxClientError()) throw ex;
      return internalQuote(request, ex.getReason());
    } catch (Exception ex) {
      return internalQuote(request, ex.getMessage());
    }
  }

  private QuoteResult internalQuote(ShippingQuoteDtos.Request request, String failureReason) {
    long extraWeightKg = Math.max(0L,
      (long) Math.ceil((request.weightGrams() - 1_000) / 1_000.0));
    long weightFee = extraWeightKg * INTERNAL_EXTRA_KG_FEE;
    boolean interProvince = !normalizeLocation(request.pickupProvince())
      .equals(normalizeLocation(request.destinationProvince()));
    long distanceFee = interProvince ? INTERNAL_INTER_PROVINCE_FEE : 0L;
    long amount = INTERNAL_BASE_FEE + weightFee + distanceFee;

    Map<String, Object> data = new LinkedHashMap<>();
    data.put("total", amount);
    data.put("service_fee", amount);
    data.put("insurance_fee", 0L);
    data.put("return_fee", 0L);
    data.put("coupon_value", 0L);
    data.put("internal_fallback", true);
    data.put("fallback_reason", "GHN_UNAVAILABLE");

    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("code", 200);
    payload.put("message", "Success");
    payload.put("data", data);

    return new QuoteResult(amount, true, "INTERNAL_FALLBACK", json.valueToTree(payload));
  }

  private QuoteResult ghn(ShippingQuoteDtos.Request r) {
    require(ghnToken, "GHN_API_TOKEN");
    require(ghnShopId, "GHN_SHOP_ID");
    var pickup = resolveAddress(r.pickupProvince(), r.pickupWard());
    var destination = resolveAddress(r.destinationProvince(), r.destinationWard());
    Map<String, Object> body = new LinkedHashMap<>();
    body.put("is_new_from_address", true);
    body.put("from_ward_id_v2", pickup.wardId());
    body.put("from_address_v2", fullAddress(r.pickupAddress(), pickup.wardName(), pickup.provinceName()));
    body.put("is_new_to_address", true);
    body.put("to_ward_id_v2", destination.wardId());
    body.put("to_address_v2", fullAddress(r.destinationAddress(), destination.wardName(), destination.provinceName()));
    body.put("weight", r.weightGrams());
    body.put("service_type_id", r.weightGrams() < 20000 ? 2 : 5);
    body.put("insurance_value", r.declaredValueVnd());
    if (r.lengthCm() != null) body.put("length", r.lengthCm());
    if (r.widthCm() != null) body.put("width", r.widthCm());
    if (r.heightCm() != null) body.put("height", r.heightCm());

    JsonNode response = post(ghnUrl + "/shiip/public-api/v2/shipping-order/fee", body, ghnToken, ghnShopId);
    if (response.path("code").asInt() != 200 || !response.path("data").hasNonNull("total"))
      throw carrierError("GHN", response);
    return new QuoteResult(response.path("data").path("total").asLong(), true, null, response);
  }

  private ResolvedAddress resolveAddress(String province, String ward) {
    JsonNode provinceData = ghnProvinces.computeIfAbsent("all", ignored -> getGhn(
      "/shiip/public-api/v3/master-data/province/all?offset=0&limit=200").path("data"));
    JsonNode provinceNode = findCatalogEntry(provinceData, province);
    if (provinceNode == null) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
      "GHN cannot match province/city: " + province);
    int provinceId = provinceNode.path("_id").asInt();
    JsonNode wardData = ghnWards.computeIfAbsent(provinceId, id -> getGhn(
      "/shiip/public-api/v3/master-data/ward/all-by-province-id?province_id=" + id + "&offset=0&limit=200").path("data"));
    JsonNode wardNode = findCatalogEntry(wardData, ward);
    if (wardNode == null) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,
      "GHN cannot match ward/commune " + ward + " in " + provinceNode.path("name").asString() + ". Update the address to a current GHN ward name.");
    return new ResolvedAddress(wardNode.path("_id").asInt(), wardNode.path("name").asString(), provinceNode.path("name").asString());
  }

  private JsonNode getGhn(String path) {
    try {
      JsonNode response = http.get().uri(URI.create(ghnUrl + path))
        .headers(h -> { h.set("Token", ghnToken); h.set("ShopId", ghnShopId); })
        .retrieve().body(JsonNode.class);
      if (response == null || response.path("code").asInt() != 200 || !response.path("data").isArray())
        throw carrierError("GHN master data", response);
      return response;
    } catch (ResponseStatusException ex) {
      throw ex;
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GHN master-data lookup failed.", ex);
    }
  }

  private JsonNode findCatalogEntry(JsonNode entries, String value) {
    if (entries == null || !entries.isArray() || value == null || value.isBlank()) return null;
    String wanted = normalizeLocation(value);
    for (JsonNode entry : entries) {
      if (normalizeLocation(entry.path("name").asString()).equals(wanted)) return entry;
      JsonNode aliases = entry.path("extension_names");
      if (aliases.isArray()) for (JsonNode alias : aliases)
        if (normalizeLocation(alias.asString()).equals(wanted)) return entry;
    }
    return null;
  }

  private String normalizeLocation(String value) {
    String normalized = Normalizer.normalize(value, Normalizer.Form.NFD).replaceAll("\\p{M}+", "")
      .replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT).trim().replaceAll("\\s+", " ");
    return normalized.replaceFirst("^(thanh pho|tp\\.?|tinh|phuong|p\\.?|xa|thi tran)\\s+", "").trim();
  }

  private String fullAddress(String line, String ward, String province) {
    return String.join(", ", Arrays.asList(line, ward, province).stream()
      .filter(value -> value != null && !value.isBlank()).toList());
  }

  private record ResolvedAddress(int wardId, String wardName, String provinceName) {}

  private JsonNode post(String uri, Object body, String token, String shopId) {
    try {
      return http.post().uri(URI.create(uri)).header("Content-Type", "application/json")
        .header("Token", token).header("ShopId", shopId).body(body).retrieve().body(JsonNode.class);
    } catch (Exception ex) {
      throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GHN quote request failed.", ex);
    }
  }

  private void require(String value, String name) {
    if (value == null || value.isBlank())
      throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, name + " is not configured.");
  }

  private ResponseStatusException carrierError(String provider, JsonNode payload) {
    String message = payload == null ? "no response" : payload.path("message").asString("invalid response");
    return new ResponseStatusException(HttpStatus.BAD_GATEWAY, provider + " rejected quote request: " + message);
  }

  public record QuoteResult(long amount, boolean available, String name, JsonNode payload) {}
}
