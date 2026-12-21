package com.example.product_services.service;

import com.example.product_services.dto.InventoryReservationDtos;
import com.example.product_services.entity.*;
import com.example.product_services.mapper.InventoryReservationMapper;
import com.example.product_services.repository.*;
import java.time.Instant;
import java.util.UUID;
import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class InventoryReservationService {

  private final InventoryReservationRepository reservations;
  private final InventoryRepository inventories;
  private final InventoryMovementRepository movements;
  private final InventoryReservationMapper mapper;
  private final InventoryRedisService inventoryRedis;

  public InventoryReservationService(
    InventoryReservationRepository reservations,
    InventoryRepository inventories,
    InventoryMovementRepository movements,
    InventoryReservationMapper mapper,
    InventoryRedisService inventoryRedis
  ) {
    this.reservations = reservations;
    this.inventories = inventories;
    this.movements = movements;
    this.mapper = mapper;
    this.inventoryRedis = inventoryRedis;
  }

  public InventoryReservationDtos.Response reserve(
    InventoryReservationDtos.CreateRequest request
  ) {
    String idempotencyKey = request.idempotencyKey().trim();
    var existing = reservations.findByIdempotencyKey(idempotencyKey);
    if (existing.isPresent()) return replay(existing.get(), request);

    InventoryEntity inventory = inventories
      .findByIdForUpdate(request.inventoryId())
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Inventory not found: " + request.inventoryId()
        )
      );

    // Re-check after acquiring the row lock to serialize requests sharing an idempotency key.
    existing = reservations.findByIdempotencyKey(idempotencyKey);
    if (existing.isPresent()) return replay(existing.get(), request);

    long available =
      inventory.getOnHandQuantity() - inventory.getReservedQuantity();
    if (available < request.quantity()) {
      throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Insufficient available stock"
      );
    }

    // Lua executes atomically. The DB row lock/version keeps Redis aligned with the
    // authoritative PostgreSQL inventory aggregate. A rolled-back DB transaction is
    // repaired on the next operation because the Redis version will no longer match.
    inventoryRedis.reserve(inventory, request.quantity());

    InventoryReservationEntity reservation = mapper.toEntity(request);
    reservation = reservations.saveAndFlush(reservation);
    inventory.setReservedQuantity(
      inventory.getReservedQuantity() + request.quantity()
    );
    inventory.setVersion(inventory.getVersion() + 1);
    inventories.save(inventory);

    recordMovement(
      inventory.getId(),
      reservation.getId(),
      "RESERVE",
      0,
      request.quantity(),
      request.orderId(),
      "Order stock reserved"
    );
    return mapper.toResponse(reservation);
  }

  @Transactional(readOnly = true)
  public InventoryReservationDtos.Response get(UUID id) {
    return mapper.toResponse(find(id));
  }

  @Transactional(readOnly = true)
  public Page<InventoryReservationDtos.Response> list(Pageable pageable) {
    return reservations.findAll(pageable).map(mapper::toResponse);
  }

  public InventoryReservationDtos.Response release(UUID id) {
    InventoryReservationEntity reservation = lockReservation(id);
    if (
      "RELEASED".equals(reservation.getReservationStatus()) ||
      "EXPIRED".equals(reservation.getReservationStatus())
    ) {
      return mapper.toResponse(reservation);
    }
    if ("ACTIVE".equals(reservation.getReservationStatus())) {
      releaseLocked(reservation, "RELEASED", "Reservation released");
      return mapper.toResponse(reservation);
    }
    if ("COMMITTED".equals(reservation.getReservationStatus())) {
      // A seller may have confirmed the order before it is cancelled. Reverse the
      // committed stock decrement instead of trying to release an inactive hold.
      InventoryEntity inventory = lockInventory(reservation.getInventoryId());
      inventoryRedis.restockCommitted(inventory, reservation.getQuantity());
      inventory.setOnHandQuantity(Math.addExact(inventory.getOnHandQuantity(), reservation.getQuantity()));
      inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
      inventories.save(inventory);
      reservation.setReservationStatus("RELEASED");
      reservation.setReleasedAt(Instant.now());
      reservations.save(reservation);
      recordMovement(inventory.getId(), reservation.getId(), "RESTOCK",
          reservation.getQuantity(), 0, reservation.getOrderId(),
          "Committed order cancellation compensation");
      return mapper.toResponse(reservation);
    }
    throw new ResponseStatusException(HttpStatus.CONFLICT,
        "Reservation in state " + reservation.getReservationStatus() + " cannot be released.");
  }

  /**
   * Commits every reservation for one seller order in one Product database
   * transaction. Locks are acquired in stable UUID order to reduce deadlocks.
   */
  public List<InventoryReservationDtos.Response> commitAll(List<UUID> reservationIds) {
    return commitAll(reservationIds, null);
  }

  public List<InventoryReservationDtos.Response> commitAll(List<UUID> reservationIds, UUID expectedOrderId) {
    if (reservationIds == null || reservationIds.isEmpty() || reservationIds.size() > 100) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "A commit command must contain between 1 and 100 reservation IDs.");
    }
    List<UUID> ids = reservationIds.stream().distinct().sorted().toList();
    if (ids.size() != reservationIds.size()) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
          "A commit command cannot contain duplicate reservation IDs.");
    }

    Map<UUID, InventoryReservationEntity> lockedReservations = new LinkedHashMap<>();
    for (UUID id : ids) lockedReservations.put(id, lockReservation(id));

    for (InventoryReservationEntity reservation : lockedReservations.values()) {
      if (expectedOrderId != null && !expectedOrderId.equals(reservation.getOrderId())) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
            "Reservation does not belong to the seller order in this commit command.");
      }
      String status = reservation.getReservationStatus();
      if (!"ACTIVE".equals(status) && !"COMMITTED".equals(status)) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
            "Reservation " + reservation.getId() + " in state " + status + " cannot be committed.");
      }
    }

    List<UUID> inventoryIds = lockedReservations.values().stream()
        .map(InventoryReservationEntity::getInventoryId).distinct().sorted().toList();
    Map<UUID, InventoryEntity> lockedInventories = new LinkedHashMap<>();
    for (UUID inventoryId : inventoryIds) lockedInventories.put(inventoryId, lockInventory(inventoryId));

    // Validate aggregate demand per inventory before making the first Redis mutation.
    Map<UUID, Long> quantitiesByInventory = new LinkedHashMap<>();
    for (InventoryReservationEntity reservation : lockedReservations.values()) {
      if ("COMMITTED".equals(reservation.getReservationStatus())) continue;
      quantitiesByInventory.merge(reservation.getInventoryId(), reservation.getQuantity(), Math::addExact);
    }
    for (Map.Entry<UUID, Long> entry : quantitiesByInventory.entrySet()) {
      InventoryEntity inventory = lockedInventories.get(entry.getKey());
      long required = entry.getValue();
      if (inventory.getOnHandQuantity() < required || inventory.getReservedQuantity() < required) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
            "Inventory aggregate is inconsistent with reservations for inventory " + entry.getKey());
      }
    }

    for (InventoryReservationEntity reservation : lockedReservations.values()) {
      if ("COMMITTED".equals(reservation.getReservationStatus())) continue;
      InventoryEntity inventory = lockedInventories.get(reservation.getInventoryId());
      inventoryRedis.confirm(inventory, reservation.getQuantity());
      inventory.setOnHandQuantity(inventory.getOnHandQuantity() - reservation.getQuantity());
      inventory.setReservedQuantity(inventory.getReservedQuantity() - reservation.getQuantity());
      inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
      inventories.save(inventory);

      reservation.setReservationStatus("COMMITTED");
      reservation.setCommittedAt(Instant.now());
      reservations.save(reservation);
      recordMovement(inventory.getId(), reservation.getId(), "COMMIT",
          -reservation.getQuantity(), -reservation.getQuantity(),
          reservation.getOrderId(), "Seller order inventory commit");
    }
    return lockedReservations.values().stream().map(mapper::toResponse).toList();
  }

  private void releaseLocked(
    InventoryReservationEntity reservation,
    String status,
    String reason
  ) {
    InventoryEntity inventory = lockInventory(reservation.getInventoryId());
    if (inventory.getReservedQuantity() < reservation.getQuantity()) {
      throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Inventory reserved quantity is inconsistent"
      );
    }

    inventoryRedis.release(inventory, reservation.getQuantity());
    inventory.setReservedQuantity(
      inventory.getReservedQuantity() - reservation.getQuantity()
    );
    inventory.setVersion(inventory.getVersion() + 1);
    inventories.save(inventory);

    reservation.setReservationStatus(status);
    reservation.setReleasedAt(Instant.now());
    reservations.save(reservation);
    recordMovement(
      inventory.getId(),
      reservation.getId(),
      "RELEASE",
      0,
      -reservation.getQuantity(),
      reservation.getOrderId(),
      reason
    );
  }

  private void recordMovement(
    UUID inventoryId,
    UUID reservationId,
    String type,
    long onHandDelta,
    long reservedDelta,
    UUID orderId,
    String reason
  ) {
    InventoryMovementEntity movement = new InventoryMovementEntity();
    movement.setInventoryId(inventoryId);
    movement.setReservationId(reservationId);
    movement.setMovementType(type);
    movement.setOnHandDelta(onHandDelta);
    movement.setReservedDelta(reservedDelta);
    movement.setReferenceType("ORDER");
    movement.setReferenceId(orderId);
    movement.setReason(reason);
    movements.save(movement);
  }

  private InventoryReservationDtos.Response replay(
    InventoryReservationEntity existing,
    InventoryReservationDtos.CreateRequest request
  ) {
    if (
      !existing.getInventoryId().equals(request.inventoryId()) ||
      !existing.getOrderId().equals(request.orderId()) ||
      existing.getQuantity() != request.quantity()
    ) {
      throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Idempotency key was already used for a different reservation"
      );
    }
    return mapper.toResponse(existing);
  }

  private InventoryEntity lockInventory(UUID id) {
    return inventories
      .findByIdForUpdate(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Inventory not found: " + id
        )
      );
  }

  private InventoryReservationEntity find(UUID id) {
    return reservations
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Reservation not found: " + id
        )
      );
  }

  private InventoryReservationEntity lockReservation(UUID id) {
    return reservations
      .findByIdForUpdate(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Reservation not found: " + id
        )
      );
  }
}
