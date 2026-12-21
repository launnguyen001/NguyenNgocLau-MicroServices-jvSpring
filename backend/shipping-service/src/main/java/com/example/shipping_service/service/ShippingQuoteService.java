package com.example.shipping_service.service;



import com.example.shipping_service.client.CarrierQuoteClient;
import com.example.shipping_service.dto.ShippingQuoteDtos;
import com.example.shipping_service.entity.ShippingQuoteEntity;
import com.example.shipping_service.repository.ShippingQuoteRepository;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;
import java.time.Instant;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class ShippingQuoteService {
  private final CarrierQuoteClient carrier;
  private final ShippingQuoteRepository quotes;
  private final ObjectMapper json;
  public ShippingQuoteService(CarrierQuoteClient carrier, ShippingQuoteRepository quotes, ObjectMapper json) {
    this.carrier=carrier;this.quotes=quotes;this.json=json;
  }
  @Transactional
  public ShippingQuoteDtos.Response quote(ShippingQuoteDtos.Request request, UUID customerId) {
    var result=carrier.quote(request);
    if(!result.available()) throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_CONTENT,"Carrier does not deliver to this destination.");
    try {
      var entity=new ShippingQuoteEntity(); entity.setId(UUID.randomUUID()); entity.setProvider(request.provider());
      entity.setCustomerId(customerId);
      entity.setAmount(result.amount()); entity.setCurrency("VND"); entity.setDeliveryAvailable(true); entity.setProviderQuoteName(result.name());
      entity.setRequestSnapshot(json.writeValueAsString(request)); entity.setResponseSnapshot(result.payload().toString());
      entity.setCreatedAt(Instant.now()); entity.setExpiresAt(Instant.now().plusSeconds(600));
      entity=quotes.save(entity);
      return new ShippingQuoteDtos.Response(entity.getId(),entity.getProvider(),entity.getAmount(),entity.getCurrency(),
        entity.isDeliveryAvailable(),entity.getProviderQuoteName(),entity.getExpiresAt(),entity.getCreatedAt());
    } catch(JacksonException ex){throw new IllegalStateException("Could not persist carrier quote snapshot.",ex);}
  }

  @Transactional(readOnly = true)
  public ShippingQuoteDtos.Details get(UUID quoteId, UUID customerId) {
    var entity = quotes.findByIdAndCustomerId(quoteId, customerId)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Shipping quote not found."));
    if (!entity.getExpiresAt().isAfter(Instant.now())) {
      throw new ResponseStatusException(HttpStatus.GONE, "Shipping quote has expired. Request a new quote.");
    }
    try {
      var request = json.readValue(entity.getRequestSnapshot(), ShippingQuoteDtos.Request.class);
      return new ShippingQuoteDtos.Details(entity.getId(), entity.getProvider(), entity.getAmount(),
        entity.getCurrency(), entity.isDeliveryAvailable(), entity.getExpiresAt(), request);
    } catch (JacksonException ex) {
      throw new IllegalStateException("Could not read carrier quote snapshot.", ex);
    }
  }
}
