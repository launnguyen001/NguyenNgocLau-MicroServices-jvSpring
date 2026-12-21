package com.example.order_service.saga.service;

import com.example.order_service.entity.MasterOrderEntity;
import com.example.order_service.entity.OrderEntity;
import com.example.order_service.event.EventEnvelope;
import com.example.order_service.repository.MasterOrderRepository;
import com.example.order_service.repository.OrderRepository;
import com.example.order_service.saga.entity.SagaInstanceEntity;
import com.example.order_service.saga.entity.SagaStepEntity;
import com.example.order_service.saga.repository.SagaInstanceRepository;
import com.example.order_service.saga.repository.SagaStepRepository;
import tools.jackson.databind.ObjectMapper;
import java.nio.ByteBuffer;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Owns the single local transaction that persists the checkout aggregate and its outbox commands. */
@Service
public class CheckoutSagaPersistenceService {
  private static final String RESERVE_TOPIC = "inventory.reserve.command.v1";

  private final MasterOrderRepository masters;
  private final OrderRepository orders;
  private final SagaInstanceRepository sagas;
  private final SagaStepRepository steps;
  private final JdbcTemplate jdbc;
  private final ObjectMapper json;

  public CheckoutSagaPersistenceService(MasterOrderRepository masters, OrderRepository orders,
      SagaInstanceRepository sagas, SagaStepRepository steps, JdbcTemplate jdbc, ObjectMapper json) {
    this.masters = masters;
    this.orders = orders;
    this.sagas = sagas;
    this.steps = steps;
    this.jdbc = jdbc;
    this.json = json;
  }

  @Transactional
  public void persist(MasterOrderEntity master, List<OrderEntity> sellerOrders,
      SagaInstanceEntity saga, List<SagaStepEntity> sagaSteps, List<PendingCommand> commands) {
    masters.saveAndFlush(master);
    orders.saveAllAndFlush(sellerOrders);
    for (OrderEntity order : sellerOrders) {
      jdbc.update("INSERT INTO order_status_history(id,order_id,from_status,to_status,actor_type,event_type,note,created_at) VALUES (?,?,?,?,?,?,?,UTC_TIMESTAMP(6))",
          uuidBytes(UUID.randomUUID()), uuidBytes(order.getId()), null, order.getStatus(),
          "SYSTEM", "CHECKOUT_CREATED", "Order created; inventory reservation is pending.");
    }
    sagas.saveAndFlush(saga);
    steps.saveAllAndFlush(sagaSteps);
    for (PendingCommand command : commands) {
      try {
        EventEnvelope<Map<String, Object>> envelope = EventEnvelope.of(
            RESERVE_TOPIC, "order-service", "CHECKOUT_SAGA", command.aggregateId(), command.payload());
        jdbc.update("INSERT INTO order_outbox (aggregate_id,event_type,event_key,payload,created_at) VALUES (?,?,?,?,?)",
            uuidBytes(command.aggregateId()), "InventoryReserveCommand", RESERVE_TOPIC,
            json.writeValueAsString(envelope), Instant.now());
      } catch (Exception ex) {
        throw new IllegalStateException("Could not persist inventory reservation command " + command.commandId(), ex);
      }
    }
  }

  private byte[] uuidBytes(UUID id) {
    return ByteBuffer.allocate(16).putLong(id.getMostSignificantBits()).putLong(id.getLeastSignificantBits()).array();
  }

  public record PendingCommand(UUID aggregateId, UUID commandId, Map<String, Object> payload) {}
}
