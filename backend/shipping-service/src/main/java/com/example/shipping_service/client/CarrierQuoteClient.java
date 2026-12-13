package com.example.shipping_service.client;



import com.example.shipping_service.dto.ShippingQuoteDtos;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.net.URI;
import java.time.Instant;
import java.util.*;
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
  public CarrierQuoteClient(RestClient.Builder builder, ObjectMapper json,
    @Value("${services.ghn.base-url}") String ghnUrl, @Value("${services.ghn.token}") String ghnToken,
    @Value("${services.ghn.shop-id}") String ghnShopId, @Value("${services.ghtk.base-url}") String ghtkUrl,
    @Value("${services.ghtk.token}") String ghtkToken, @Value("${services.ghtk.client-source}") String ghtkSource) {
    this.http=builder.clone().baseUrl(ghtkUrl).build(); this.json=json; this.ghnUrl=ghnUrl; this.ghnToken=ghnToken; this.ghnShopId=ghnShopId;
    this.ghtkUrl=ghtkUrl; this.ghtkToken=ghtkToken; this.ghtkSource=ghtkSource;
  }
  public QuoteResult quote(ShippingQuoteDtos.Request r) {
    return switch (r.provider()) { case "GHN" -> ghn(r); case "GHTK" -> ghtk(r); default -> throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"Unsupported carrier."); };
  }
  private QuoteResult ghn(ShippingQuoteDtos.Request r) {
    require(ghnToken,"GHN_API_TOKEN"); require(ghnShopId,"GHN_SHOP_ID");
    if(r.toDistrictId()==null || r.toWardCode()==null || r.fromDistrictId()==null || r.fromWardCode()==null)
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,"GHN quote requires pickup/destination district IDs and ward codes.");
    Map<String,Object> body=new LinkedHashMap<>(); body.put("weight",r.weightGrams()); body.put("from_district_id",r.fromDistrictId());
    body.put("from_ward_code",r.fromWardCode()); body.put("to_district_id",r.toDistrictId()); body.put("to_ward_code",r.toWardCode());
    body.put("service_type_id",r.weightGrams()<20000?2:5); body.put("insurance_value",r.declaredValueVnd());
    if(r.lengthCm()!=null) body.put("length",r.lengthCm()); if(r.widthCm()!=null) body.put("width",r.widthCm()); if(r.heightCm()!=null) body.put("height",r.heightCm());
    JsonNode response=post(ghnUrl+"/shiip/public-api/v2/shipping-order/fee",body,ghnToken,ghnShopId);
    if(response.path("code").asInt()!=200 || !response.path("data").hasNonNull("total")) throw carrierError("GHN",response);
    return new QuoteResult(response.path("data").path("total").asLong(),true,null,response);
  }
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
