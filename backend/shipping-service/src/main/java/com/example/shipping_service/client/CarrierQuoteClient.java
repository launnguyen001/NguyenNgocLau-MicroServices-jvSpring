package com.example.shipping_service.client;



import com.example.shipping_service.dto.ShippingQuoteDtos;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.text.Normalizer;
import java.time.Instant;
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
  private final RestClient http;
  private final ObjectMapper json;
  private final String ghnUrl, ghnToken, ghnShopId, ghtkUrl, ghtkToken, ghtkSource;
  private final Map<String, JsonNode> ghnProvinces = new ConcurrentHashMap<>();
  private final Map<Integer, JsonNode> ghnWards = new ConcurrentHashMap<>();
  public CarrierQuoteClient(RestClient.Builder builder, ObjectMapper json,
    @Value("${services.ghn.base-url}") String ghnUrl, @Value("${services.ghn.token}") String ghnToken,
    @Value("${services.ghn.shop-id}") String ghnShopId, @Value("${services.ghtk.base-url}") String ghtkUrl,
    @Value("${services.ghtk.token}") String ghtkToken, @Value("${services.ghtk.client-source}") String ghtkSource) {
    this.http=builder.clone().build(); this.json=json; this.ghnUrl=ghnUrl; this.ghnToken=ghnToken; this.ghnShopId=ghnShopId;
    this.ghtkUrl=ghtkUrl; this.ghtkToken=ghtkToken; this.ghtkSource=ghtkSource;
  }
  public QuoteResult quote(ShippingQuoteDtos.Request r) {
    return switch (r.provider()) { case "GHN" -> ghn(r); case "GHTK" -> ghtk(r); default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported carrier."); };
  }
  private QuoteResult ghn(ShippingQuoteDtos.Request r) {
    require(ghnToken,"GHN_API_TOKEN"); require(ghnShopId,"GHN_SHOP_ID");
    var pickup = resolveAddress(r.pickupProvince(), r.pickupWard());
    var destination = resolveAddress(r.destinationProvince(), r.destinationWard());
    Map<String,Object> body=new LinkedHashMap<>();
    body.put("is_new_from_address", true); body.put("from_ward_id_v2", pickup.wardId());
    body.put("from_address_v2", fullAddress(r.pickupAddress(), pickup.wardName(), pickup.provinceName()));
    body.put("is_new_to_address", true); body.put("to_ward_id_v2", destination.wardId());
    body.put("to_address_v2", fullAddress(r.destinationAddress(), destination.wardName(), destination.provinceName()));
    body.put("weight",r.weightGrams());
    body.put("service_type_id",r.weightGrams()<20000?2:5); body.put("insurance_value",r.declaredValueVnd());
    if(r.lengthCm()!=null) body.put("length",r.lengthCm()); if(r.widthCm()!=null) body.put("width",r.widthCm()); if(r.heightCm()!=null) body.put("height",r.heightCm());
    JsonNode response=post(ghnUrl+"/shiip/public-api/v2/shipping-order/fee",body,ghnToken,ghnShopId);
    if(response.path("code").asInt()!=200 || !response.path("data").hasNonNull("total")) throw carrierError("GHN",response);
    return new QuoteResult(response.path("data").path("total").asLong(),true,null,response);
  }

  private ResolvedAddress resolveAddress(String province, String ward) {
    JsonNode provinceData = ghnProvinces.computeIfAbsent("all", ignored -> getGhn(
      "/shiip/public-api/v3/master-data/province/all?offset=0&limit=200").path("data"));
    JsonNode provinceNode = findCatalogEntry(provinceData, province);
    if (provinceNode == null) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
      "GHN cannot match province/city: " + province);
    int provinceId = provinceNode.path("_id").asInt();
    JsonNode wardData = ghnWards.computeIfAbsent(provinceId, id -> getGhn(
      "/shiip/public-api/v3/master-data/ward/all-by-province-id?province_id=" + id + "&offset=0&limit=200").path("data"));
    JsonNode wardNode = findCatalogEntry(wardData, ward);
    if (wardNode == null) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
      "GHN cannot match ward/commune " + ward + " in " + provinceNode.path("name").asText() + ". Update the address to a current GHN ward name.");
    return new ResolvedAddress(wardNode.path("_id").asInt(), wardNode.path("name").asText(), provinceNode.path("name").asText());
  }

  private JsonNode getGhn(String path) {
    try {
      JsonNode response = http.get().uri(URI.create(ghnUrl + path))
        .headers(h -> { h.set("Token", ghnToken); h.set("ShopId", ghnShopId); })
        .retrieve().body(JsonNode.class);
      if (response == null || response.path("code").asInt() != 200 || !response.path("data").isArray())
        throw carrierError("GHN master data", response);
      return response;
    } catch (ResponseStatusException ex) { throw ex; }
    catch (Exception ex) { throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "GHN master-data lookup failed.", ex); }
  }

  private JsonNode findCatalogEntry(JsonNode entries, String value) {
    if (entries == null || !entries.isArray() || value == null || value.isBlank()) return null;
    String wanted = normalizeLocation(value);
    for (JsonNode entry : entries) {
      if (normalizeLocation(entry.path("name").asText()).equals(wanted)) return entry;
      JsonNode aliases = entry.path("extension_names");
      if (aliases.isArray()) for (JsonNode alias : aliases)
        if (normalizeLocation(alias.asText()).equals(wanted)) return entry;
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
  private QuoteResult ghtk(ShippingQuoteDtos.Request r) {
    require(ghtkToken,"GHTK_API_TOKEN");
    JsonNode response;
    try {
      response=http.get().uri(builder -> builder.path("/services/shipment/fee")
        .queryParam("pick_province",r.pickupProvince()).queryParam("pick_district",r.pickupDistrict())
        .queryParam("pick_ward",r.pickupWard()).queryParam("pick_address",r.pickupAddress())
        .queryParam("province",r.destinationProvince()).queryParam("district",r.destinationDistrict())
        .queryParam("ward",r.destinationWard()).queryParam("address",r.destinationAddress())
        .queryParam("weight",r.weightGrams()).queryParam("value",r.declaredValueVnd()).build())
        .headers(h->{h.set("Token",ghtkToken);if(ghtkSource!=null&&!ghtkSource.isBlank())h.set("X-Client-Source",ghtkSource);})
        .retrieve().body(JsonNode.class);
    } catch(Exception ex){throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"GHTK quote request failed.",ex);}
    if(response==null || !response.path("success").asBoolean() || !response.path("fee").hasNonNull("fee")) throw carrierError("GHTK",response);
    boolean available=response.path("fee").path("delivery").asBoolean(false);
    return new QuoteResult(response.path("fee").path("fee").asLong(),available,response.path("fee").path("name").asText(null),response);
  }
  private JsonNode post(String uri,Object body,String token,String shopId) {
    try { return http.post().uri(URI.create(uri)).header("Content-Type","application/json").header("Token",token).header("ShopId",shopId).body(body).retrieve().body(JsonNode.class); }
    catch(Exception ex){throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,"GHN quote request failed.",ex);}
  }
  private void require(String value,String name){if(value==null||value.isBlank())throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,name+" is not configured.");}
  private ResponseStatusException carrierError(String provider,JsonNode payload){String message=payload==null?"no response":payload.path("message").asText("invalid response");return new ResponseStatusException(HttpStatus.BAD_GATEWAY,provider+" rejected quote request: "+message);}
  public record QuoteResult(long amount,boolean available,String name,JsonNode payload){}
}
