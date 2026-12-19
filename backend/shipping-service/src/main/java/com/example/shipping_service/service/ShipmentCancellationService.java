package com.example.shipping_service.service;

import com.example.shipping_service.client.CarrierQuoteClient;
import com.example.shipping_service.entity.ShipmentEntity;
import com.example.shipping_service.repository.ShipmentRepository;
import java.time.Instant;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.JsonNode;

@Service
public class ShipmentCancellationService {
  private static final Set<String> CARRIER_PICKED_OR_LATER =
      Set.of("PICKED_UP", "IN_TRANSIT", "DELIVERED", "RETURNED");
  private final ShipmentRepository shipments;
  private final CarrierQuoteClient carrier;

  public ShipmentCancellationService(ShipmentRepository shipments, CarrierQuoteClient carrier) {
    this.shipments = shipments; this.carrier = carrier;
  }

  public boolean cancelForCustomer(UUID orderId, UUID customerId) {
    List<ShipmentEntity> rows = shipments.findByOrderId(orderId);
    for (ShipmentEntity shipment : rows) {
      if (!customerId.equals(shipment.getCustomerId())) {
        throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Shipment not found.");
      }
      if (!cancelOne(shipment)) return false;
    }
    // No shipment means Shipping has not received seller confirmation yet.
    return true;
  }

  public void cancelFromOrderEvent(UUID orderId) {
    for (ShipmentEntity shipment : shipments.findByOrderId(orderId)) cancelOne(shipment);
  }

  private boolean cancelOne(ShipmentEntity shipment) {
    String status = shipment.getStatus();
    if ("CANCELLED".equals(status)) return true;
    if (CARRIER_PICKED_OR_LATER.contains(status)) return false;

    if ("CREATED".equals(status)) {
      if (shipment.getCarrierOrderCode() == null || shipment.getCarrierOrderCode().isBlank()) return false;
      JsonNode response = carrier.cancelShipment(shipment.getCarrierOrderCode());
      if (response == null || response.path("code").asInt() != 200
          || !response.path("data").isArray() || response.path("data").size() == 0
          || !response.path("data").get(0).path("result").asBoolean(false)) {
        return false;
      }
    }
    // CREATE_PENDING may be racing the external create call. The creation
    // service re-checks this state after GHN responds and cancels by client code.
    shipment.setStatus("CANCELLED");
    shipment.setUpdatedAt(Instant.now());
    shipments.save(shipment);
    return true;
  }
}
