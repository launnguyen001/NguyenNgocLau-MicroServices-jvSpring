package com.example.shipping_service.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import com.example.shipping_service.client.CarrierQuoteClient;
import com.example.shipping_service.dto.ShippingQuoteDtos;
import com.example.shipping_service.entity.ShippingQuoteEntity;
import com.example.shipping_service.repository.ShippingQuoteRepository;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.ObjectMapper;

class ShippingQuoteServiceTest {
  private CarrierQuoteClient carrier;
  private ShippingQuoteRepository quotes;
  private ObjectMapper json;
  private ShippingQuoteService service;

  @BeforeEach
  void setUp() {
    carrier = mock(CarrierQuoteClient.class);
    quotes = mock(ShippingQuoteRepository.class);
    json = new ObjectMapper();
    service = new ShippingQuoteService(carrier, quotes, json);
  }

  @Test
  void storesQuoteForTheAuthenticatedCustomer() throws Exception {
    UUID customerId = UUID.randomUUID();
    var request = validRequest();
    var result = new CarrierQuoteClient.QuoteResult(25000, true, "GHTK standard", json.readTree("{}"));
    when(carrier.quote(request)).thenReturn(result);
    when(quotes.save(any())).thenAnswer(invocation -> invocation.getArgument(0));

    var response = service.quote(request, customerId);

    var saved = org.mockito.ArgumentCaptor.forClass(ShippingQuoteEntity.class);
    verify(quotes).save(saved.capture());
    assertEquals(customerId, saved.getValue().getCustomerId());
    assertEquals(request, json.readValue(saved.getValue().getRequestSnapshot(), ShippingQuoteDtos.Request.class));
    assertEquals(25000, response.amount());
    assertEquals("GHTK", response.provider());
  }

  @Test
  void returnsTheStoredRequestForItsCustomer() throws Exception {
    UUID customerId = UUID.randomUUID();
    UUID quoteId = UUID.randomUUID();
    var request = validRequest();
    var entity = quoteEntity(quoteId, customerId, request, Instant.now().plusSeconds(60));
    when(quotes.findByIdAndCustomerId(quoteId, customerId)).thenReturn(Optional.of(entity));

    var details = service.get(quoteId, customerId);

    assertEquals(quoteId, details.id());
    assertEquals(25000, details.amount());
    assertEquals(request, details.request());
  }

  @Test
  void doesNotReturnAQuoteOwnedByAnotherCustomer() {
    UUID quoteId = UUID.randomUUID();
    UUID requestingCustomerId = UUID.randomUUID();
    when(quotes.findByIdAndCustomerId(quoteId, requestingCustomerId)).thenReturn(Optional.empty());

    var error = assertThrows(ResponseStatusException.class, () -> service.get(quoteId, requestingCustomerId));

    assertEquals(404, error.getStatusCode().value());
  }

  @Test
  void rejectsExpiredQuotes() throws Exception {
    UUID customerId = UUID.randomUUID();
    UUID quoteId = UUID.randomUUID();
    var entity = quoteEntity(quoteId, customerId, validRequest(), Instant.now().minusSeconds(1));
    when(quotes.findByIdAndCustomerId(quoteId, customerId)).thenReturn(Optional.of(entity));

    var error = assertThrows(ResponseStatusException.class, () -> service.get(quoteId, customerId));

    assertEquals(410, error.getStatusCode().value());
  }

  private ShippingQuoteDtos.Request validRequest() {
    return new ShippingQuoteDtos.Request("GHTK", "Hà Nội", "Cầu Giấy", "Dịch Vọng", "12 Phố Kho",
      "Hà Nội", "Ba Đình", "Phúc Xá", "1 Phố Nhận", 500, 150000, 20, 15, 10, null, null, null, null);
  }

  private ShippingQuoteEntity quoteEntity(UUID id, UUID customerId, ShippingQuoteDtos.Request request,
      Instant expiresAt) throws Exception {
    var entity = new ShippingQuoteEntity();
    entity.setId(id);
    entity.setCustomerId(customerId);
    entity.setProvider("GHTK");
    entity.setAmount(25000);
    entity.setCurrency("VND");
    entity.setDeliveryAvailable(true);
    entity.setRequestSnapshot(json.writeValueAsString(request));
    entity.setResponseSnapshot("{}");
    entity.setCreatedAt(Instant.now());
    entity.setExpiresAt(expiresAt);
    return entity;
  }
}
