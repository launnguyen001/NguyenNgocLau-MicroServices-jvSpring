package com.example.shipping_service.service;

import com.example.shipping_service.client.CarrierQuoteClient;
import com.example.shipping_service.client.UserServicePickupAddressClient;
import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.repository.ShipmentRepository;
import com.example.shipping_service.repository.ShippingQuoteRepository;
import com.example.shipping_service.dto.ShippingQuoteDtos;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.client.RestClientResponseException;

@Service
public class ShipmentCreationService {
  private static final Logger log = LoggerFactory.getLogger(ShipmentCreationService.class);
  private static final long GHN_MAX_WEIGHT_GRAMS = 50_000L;
  private static final long GHN_MAX_INSURANCE_VND = 5_000_000L;

  private final ShipmentRepository shipments;
  private final ShippingQuoteRepository quotes;
  private final CarrierQuoteClient carrier;
  private final UserServicePickupAddressClient user;
  private final ShipmentResultPersistence results;
  private final ObjectMapper json;

  public ShipmentCreationService(ShipmentRepository shipments, ShippingQuoteRepository quotes,
      CarrierQuoteClient carrier, UserServicePickupAddressClient user,
      ShipmentResultPersistence results, ObjectMapper json) {
    this.shipments = shipments; this.quotes = quotes; this.carrier = carrier;
    this.user = user; this.results = results; this.json = json;
  }

  public void create(UUID shipmentId) {
    ShipmentEntity shipment = shipments.findById(shipmentId).orElse(null);
    if (shipment == null || !("CREATE_PENDING".equals(shipment.getStatus())
        || "READY_FOR_CARRIER".equals(shipment.getStatus()))) return;
    try {
      var quoteEntity = quotes.findById(shipment.getShippingQuoteId())
          .orElseThrow(() -> new InvalidShipmentException("SHIPPING_QUOTE_NOT_FOUND",
              "The selected shipping quote snapshot is unavailable.", "PLATFORM"));
      ShippingQuoteDtos.Request quote = json.readValue(quoteEntity.getRequestSnapshot(), ShippingQuoteDtos.Request.class);
      JsonNode recipient = json.readTree(shipment.getAddressSnapshot());
      JsonNode lines = json.readTree(shipment.getItemsSnapshot());
      var pickup = user.get(shipment.getSellerId(), UUID.fromString(recipient.path("pickupAddressId").asString()));
      Map<String, Object> request = buildRequest(shipment, quote, pickup, recipient, lines);
      JsonNode response = carrier.createShipment(request);
      if (response == null || response.path("code").asInt() != 200
          || response.path("data").path("order_code").asString().isBlank()) {
        String message = response == null ? "GHN returned an empty response."
            : response.path("message").asString("GHN rejected shipment creation.");
        String code = response == null ? "GHN_EMPTY_RESPONSE"
            : response.path("code_message").asString("GHN_CREATE_REJECTED");
        results.failed(shipmentId, code, message, "CARRIER");
        return;
      }
      String carrierCode = response.path("data").path("order_code").asString();
      ShipmentEntity latest = shipments.findById(shipmentId).orElse(null);
      if (latest != null && "CANCELLED".equals(latest.getStatus())) {
        // Cancellation may race the in-flight GHN create request. The stable
        // client_order_code lets us cancel the just-created carrier order.
        carrier.cancelShipment(carrierCode);
        return;
      }
      if (!results.created(shipmentId, carrierCode)) carrier.cancelShipment(carrierCode);
    } catch (InvalidShipmentException ex) {
      results.failed(shipmentId, ex.code, ex.getMessage(), ex.responsibleParty);
    } catch (RestClientResponseException ex) {
      if (ex.getStatusCode().is4xxClientError()) {
        results.failed(shipmentId, "GHN_HTTP_" + ex.getStatusCode().value(),
            ex.getResponseBodyAsString().isBlank() ? "GHN rejected shipment creation." : ex.getResponseBodyAsString(), "CARRIER");
      } else {
        log.warn("GHN returned a transient server error for shipment {}; it will be retried.", shipmentId, ex);
      }
    } catch (ResponseStatusException ex) {
      // Configuration or trusted-directory errors are actionable and must not
      // be retried indefinitely as if GHN had a transient network outage.
      results.failed(shipmentId, "SELLER_PICKUP_ADDRESS_UNAVAILABLE",
          ex.getReason() == null ? "Could not read the seller pickup address." : ex.getReason(), ex.getStatusCode().value() == 422 ? "SELLER" : "PLATFORM");
    } catch (Exception ex) {
      // A timeout can occur after GHN accepted the order. Keep CREATE_PENDING
      // and retry with the same client_order_code (shipment UUID), which GHN
      // documents as its idempotent create-order key.
      log.warn("GHN create shipment attempt failed for shipment {}; will retry with the same client order code.",
          shipmentId, ex);
    }
  }

  @Scheduled(fixedDelayString = "${SHIPPING_CREATE_RETRY_MILLIS:30000}")
  public void retryPending() {
    for (ShipmentEntity shipment : shipments.findTop20ByStatusInOrderByCreatedAtAsc(List.of("CREATE_PENDING", "READY_FOR_CARRIER"))) {
      create(shipment.getId());
    }
  }

  private Map<String, Object> buildRequest(ShipmentEntity shipment, ShippingQuoteDtos.Request quote,
      UserServicePickupAddressClient.PickupAddress pickup, JsonNode recipient, JsonNode lines) {
    if (pickup == null || pickup.contactName() == null || pickup.contactName().isBlank()
        || pickup.contactPhoneE164() == null || pickup.contactPhoneE164().isBlank()) {
      throw new InvalidShipmentException("SELLER_PICKUP_CONTACT_MISSING",
          "Seller pickup contact name or phone is missing.", "SELLER");
    }
    long weight = quote.weightGrams();
    if (weight <= 0 || weight > GHN_MAX_WEIGHT_GRAMS) {
      throw new InvalidShipmentException("GHN_WEIGHT_OUT_OF_RANGE",
          "GHN accepts shipment weights up to 50,000 grams.", "SELLER");
    }
    int length = positiveDimension(quote.lengthCm(), 20);
    int width = positiveDimension(quote.widthCm(), 15);
    int height = positiveDimension(quote.heightCm(), 10);
    int serviceType = weight < 20_000 ? 2 : 5;

    // Use the immutable quote request's address snapshots, not the seller's
    // mutable current address record. The internal lookup above is only for
    // private sender contact fields and verifies the selected address still exists.
    String fromAddress = join(quote.pickupAddress(), quote.pickupWard(), quote.pickupProvince());
    String toAddress = join(quote.destinationAddress(), quote.destinationWard(), quote.destinationProvince());
    if (fromAddress.isBlank() || toAddress.isBlank()) {
      throw new InvalidShipmentException("SHIPMENT_ADDRESS_INCOMPLETE",
          "Sender or recipient address snapshot is incomplete.", "PLATFORM");
    }

    List<Map<String, Object>> items = new ArrayList<>();
    long totalQuantity = 0;
    for (JsonNode line : lines) totalQuantity += Math.max(0, line.path("quantity").asLong());
    long perUnitWeight = totalQuantity == 0 ? 500 : Math.max(1, (weight + totalQuantity - 1) / totalQuantity);
    BigDecimal orderValue = BigDecimal.ZERO;
    StringBuilder content = new StringBuilder();
    for (JsonNode line : lines) {
      String name = line.path("skuLabel").asString("Marketplace item");
      long quantity = line.path("quantity").asLong();
      BigDecimal unitPrice = new BigDecimal(line.path("unitPrice").toString());
      if (quantity <= 0) continue;
      orderValue = orderValue.add(unitPrice.multiply(BigDecimal.valueOf(quantity)));
      Map<String, Object> item = new LinkedHashMap<>();
      item.put("name", name.length() > 512 ? name.substring(0, 512) : name);
      item.put("code", line.path("skuId").asString());
      item.put("quantity", quantity);
      item.put("price", unitPrice.setScale(0, RoundingMode.CEILING).longValue());
      if (serviceType == 5) {
        item.put("length", length); item.put("width", width); item.put("height", height);
        item.put("weight", Math.toIntExact(perUnitWeight));
      }
      items.add(item);
      if (content.length() > 0) content.append(", ");
      content.append(name).append(" x").append(quantity);
    }
    if (items.isEmpty()) throw new InvalidShipmentException("SHIPMENT_ITEMS_EMPTY",
        "Shipment has no valid items.", "PLATFORM");

    Map<String, Object> body = new LinkedHashMap<>();
    body.put("client_order_code", shipment.getId().toString());
    body.put("payment_type_id", 1); // marketplace settles carrier fee; checkout already charged shipping.
    body.put("required_note", "KHONGCHOXEMHANG");
    body.put("is_new_from_address", true);
    body.put("is_new_to_address", true);
    body.put("is_new_return_address", true);
    body.put("from_name", pickup.contactName());
    body.put("from_phone", carrierPhone(pickup.contactPhoneE164()));
    body.put("from_address", fromAddress);
    body.put("from_ward_name", quote.pickupWard());
    body.put("from_province_name", quote.pickupProvince());
    body.put("return_name", pickup.contactName());
    body.put("return_phone", carrierPhone(pickup.contactPhoneE164()));
    body.put("return_address", fromAddress);
    body.put("return_ward_name", quote.pickupWard());
    body.put("return_province_name", quote.pickupProvince());
    body.put("to_name", recipient.path("recipientName").asString());
    body.put("to_phone", carrierPhone(recipient.path("recipientPhone").asString()));
    body.put("to_address", toAddress);
    body.put("to_ward_name", recipient.path("ward").asString());
    body.put("to_province_name", recipient.path("city").asString());
    body.put("weight", weight);
    body.put("length", length); body.put("width", width); body.put("height", height);
    body.put("service_type_id", serviceType);
    body.put("cod_amount", 0);
    body.put("insurance_value", Math.min(orderValue.setScale(0, RoundingMode.CEILING).longValue(), GHN_MAX_INSURANCE_VND));
    body.put("order_value", orderValue.setScale(0, RoundingMode.CEILING).longValue());
    body.put("content", content.length() > 2000 ? content.substring(0, 2000) : content.toString());
    body.put("items", items);
    return body;
  }

  private String carrierPhone(String value) {
    String digits = value == null ? "" : value.replaceAll("\\D", "");
    if (digits.startsWith("84") && digits.length() >= 11) return "0" + digits.substring(2);
    return digits;
  }
  private int positiveDimension(Integer value, int fallback) {
    return value == null || value <= 0 ? fallback : Math.min(value, 200);
  }
  private String join(String... values) {
    return java.util.Arrays.stream(values).filter(v -> v != null && !v.isBlank())
        .map(String::trim).collect(java.util.stream.Collectors.joining(", "));
  }

  private static final class InvalidShipmentException extends RuntimeException {
    private final String code;
    private final String responsibleParty;
    private InvalidShipmentException(String code, String message, String responsibleParty) {
      super(message); this.code = code; this.responsibleParty = responsibleParty;
    }
  }
}
