package com.example.product_services.service;

import com.example.product_services.dto.InventoryReservationDtos;
import com.example.product_services.entity.*;
import com.example.product_services.mapper.InventoryReservationMapper;
import com.example.product_services.repository.*;
import com.example.product_services.service.InventoryRedisService.AllocationState;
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
  private final InventoryMovementRecorder movementRecorder;
  private final InventoryReservationMapper mapper;
  private final InventoryRedisService inventoryRedis;
  private final FlashSalePoolCoordinator flashCoordinator;

  public InventoryReservationService(
    InventoryReservationRepository reservations,
    InventoryRepository inventories,
    InventoryMovementRecorder movementRecorder,
    InventoryReservationMapper mapper,
    InventoryRedisService inventoryRedis,
    FlashSalePoolCoordinator flashCoordinator
  ) {
    this.reservations = reservations;
    this.inventories = inventories;
    this.movementRecorder = movementRecorder;
    this.mapper = mapper;
    this.inventoryRedis = inventoryRedis;
    this.flashCoordinator = flashCoordinator;
  }

  public InventoryReservationDtos.Response reserve(
    InventoryReservationDtos.CreateRequest request
  ) {
    String source = request.effectiveSourceOrder();
    if (!InventoryRedisService.SOURCE_NORMAL.equals(source) &&
        !InventoryRedisService.SOURCE_FLASH_SALE.equals(source)) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Unknown sourceOrder: " + source);
    }
    boolean flash = InventoryRedisService.SOURCE_FLASH_SALE.equals(source);
    UUID lineId = request.flashSaleLineId();
    if (flash && lineId == null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "flashSaleLineId is required for FLASH_SALE");
    }
    if (!flash && lineId != null) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "flashSaleLineId is only allowed for FLASH_SALE");
    }

    String idempotencyKey = request.idempotencyKey().trim();
    var existing = reservations.findByIdempotencyKey(idempotencyKey);
    if (existing.isPresent()) return replay(existing.get(), request);

    // Unified lock order: campaign -> line -> allocation -> inventory.
    FlashSalePoolCoordinator.AllocationContext flashContext = flash
      ? flashCoordinator.lockForReserve(lineId, null)
      : null;
    InventoryEntity inventory = lockInventory(request.inventoryId());
    if (flash && !flashContext.inventoryId().equals(inventory.getId())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
        "Flash Sale line belongs to a different SKU/inventory");
    }

    // Re-check after acquiring the row lock to serialize requests sharing an idempotency key.
    existing = reservations.findByIdempotencyKey(idempotencyKey);
    if (existing.isPresent()) return replay(existing.get(), request);

    if (flash && flashContext.allocatedQuantity() < request.quantity()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient Flash Sale allocated stock for line");
    }
    if (!flash && inventory.getOnHandQuantity() < request.quantity()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient available stock");
    }

    // Lua executes atomically. The DB row locks/versions keep Redis aligned with the
    // authoritative PostgreSQL aggregate. A rolled-back DB transaction is repaired on the
    // next operation because the Redis versions will no longer match.
    if (flash) {
      inventoryRedis.reserve(inventory, request.quantity(), source, true,
        new AllocationState(lineId, flashContext.version(), flashContext.allocatedQuantity()));
      flashCoordinator.applyReserve(flashContext.allocationId(), request.quantity());
      inventory.setAllocatedQuantity(
        Math.subtractExact(inventory.getAllocatedQuantity(), request.quantity()));
      inventory.setReservedQuantity(
        Math.addExact(inventory.getReservedQuantity(), request.quantity()));
      inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
      inventories.save(inventory);
    } else {
      inventoryRedis.reserve(inventory, request.quantity());
      inventory.setOnHandQuantity(
        Math.subtractExact(inventory.getOnHandQuantity(), request.quantity()));
      inventory.setReservedQuantity(
        Math.addExact(inventory.getReservedQuantity(), request.quantity()));
      inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
      inventories.save(inventory);
    }

    InventoryReservationEntity reservation = mapper.toEntity(request);
    reservation = reservations.saveAndFlush(reservation);

    movementRecorder.record(
      inventory.getId(), reservation.getId(), "RESERVE",
      flash ? 0 : -request.quantity(),
      flash ? -request.quantity() : 0,
      request.quantity(),
      reservation.getOrderId(), flashContext == null ? null : flashContext.campaignId(), lineId,
      flash ? "Flash Sale stock reserved" : "Order stock reserved",
      "reserve:" + idempotencyKey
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
      releaseLocked(reservation);
      return mapper.toResponse(reservation);
    }
    if ("COMMITTED".equals(reservation.getReservationStatus())) {
      restockCommitted(reservation);
      return mapper.toResponse(reservation);
    }
    throw new ResponseStatusException(HttpStatus.CONFLICT,
      "Reservation in state " + reservation.getReservationStatus() + " cannot be released.");
  }

  /**
   * Commits every reservation for one seller order in one Product database transaction.
   * Locks are acquired in stable UUID order to reduce deadlocks.
   * Meaning B: commit only decreases reserved; neither on_hand nor allocated changes.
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

    Map<UUID, Long> quantitiesByInventory = new LinkedHashMap<>();
    for (InventoryReservationEntity reservation : lockedReservations.values()) {
      if ("COMMITTED".equals(reservation.getReservationStatus())) continue;
      quantitiesByInventory.merge(reservation.getInventoryId(), reservation.getQuantity(), Math::addExact);
    }
    for (Map.Entry<UUID, Long> entry : quantitiesByInventory.entrySet()) {
      InventoryEntity inventory = lockedInventories.get(entry.getKey());
      if (inventory.getReservedQuantity() < entry.getValue()) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
          "Inventory reserved quantity is inconsistent with reservations for inventory " + entry.getKey());
      }
    }

    for (InventoryReservationEntity reservation : lockedReservations.values()) {
      if ("COMMITTED".equals(reservation.getReservationStatus())) continue;
      InventoryEntity inventory = lockedInventories.get(reservation.getInventoryId());
      inventoryRedis.confirm(inventory, reservation.getQuantity());
      inventory.setReservedQuantity(
        Math.subtractExact(inventory.getReservedQuantity(), reservation.getQuantity()));
      inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
      inventories.save(inventory);

      reservation.setReservationStatus("COMMITTED");
      reservation.setCommittedAt(Instant.now());
      reservations.save(reservation);
      movementRecorder.record(inventory.getId(), reservation.getId(), "COMMIT",
        0, 0, -reservation.getQuantity(), reservation.getOrderId(),
        null, reservation.getFlashSaleLineId(), "Seller order inventory commit",
        "commit:" + reservation.getId());
    }
    return lockedReservations.values().stream().map(mapper::toResponse).toList();
  }

  private void releaseLocked(InventoryReservationEntity reservation) {
    String source = reservation.getSourceOrder() == null
      ? InventoryRedisService.SOURCE_NORMAL : reservation.getSourceOrder();
    boolean flash = InventoryRedisService.SOURCE_FLASH_SALE.equals(source);
    UUID lineId = reservation.getFlashSaleLineId();
    FlashSalePoolCoordinator.AllocationContext ctx = flash
      ? flashCoordinator.lockForReleaseOrRestock(lineId, null)
      : null;
    InventoryEntity inventory = lockInventory(reservation.getInventoryId());
    if (flash && !ctx.inventoryId().equals(inventory.getId())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
        "Flash Sale line belongs to a different inventory");
    }
    if (inventory.getReservedQuantity() < reservation.getQuantity()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
        "Inventory reserved quantity is inconsistent");
    }

    boolean toAllocation = flash && ctx.campaignActive();

    if (toAllocation) {
      inventoryRedis.release(inventory, reservation.getQuantity(), source, false,
        new AllocationState(lineId, ctx.version(), ctx.allocatedQuantity()));
      flashCoordinator.applyRelease(ctx.allocationId(), reservation.getQuantity());
      inventory.setAllocatedQuantity(
        Math.addExact(inventory.getAllocatedQuantity(), reservation.getQuantity()));
      inventory.setReservedQuantity(
        Math.subtractExact(inventory.getReservedQuantity(), reservation.getQuantity()));
      inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
      inventories.save(inventory);
    } else {
      inventoryRedis.release(inventory, reservation.getQuantity(), source, flash, null);
      inventory.setOnHandQuantity(
        Math.addExact(inventory.getOnHandQuantity(), reservation.getQuantity()));
      inventory.setReservedQuantity(
        Math.subtractExact(inventory.getReservedQuantity(), reservation.getQuantity()));
      inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
      inventories.save(inventory);
    }

    reservation.setReservationStatus("RELEASED");
    reservation.setReleasedAt(Instant.now());
    reservations.save(reservation);
    movementRecorder.record(
      inventory.getId(), reservation.getId(), "RELEASE",
      toAllocation ? 0 : reservation.getQuantity(),
      toAllocation ? reservation.getQuantity() : 0,
      -reservation.getQuantity(),
      reservation.getOrderId(), ctx == null ? null : ctx.campaignId(), lineId,
      toAllocation ? "Flash Sale reservation released to allocation" : "Reservation released to on-hand",
      "release:" + reservation.getId()
    );
  }

  private void restockCommitted(InventoryReservationEntity reservation) {
    String source = reservation.getSourceOrder() == null
      ? InventoryRedisService.SOURCE_NORMAL : reservation.getSourceOrder();
    boolean flash = InventoryRedisService.SOURCE_FLASH_SALE.equals(source);
    UUID lineId = reservation.getFlashSaleLineId();
    FlashSalePoolCoordinator.AllocationContext ctx = flash
      ? flashCoordinator.lockForReleaseOrRestock(lineId, null)
      : null;
    InventoryEntity inventory = lockInventory(reservation.getInventoryId());
    if (flash && !ctx.inventoryId().equals(inventory.getId())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
        "Flash Sale line belongs to a different inventory");
    }
    boolean toAllocation = flash && ctx.campaignActive();

    if (toAllocation) {
      inventoryRedis.restockCommitted(inventory, reservation.getQuantity(), source, true,
        new AllocationState(lineId, ctx.version(), ctx.allocatedQuantity()));
      flashCoordinator.applyRelease(ctx.allocationId(), reservation.getQuantity());
      inventory.setAllocatedQuantity(
        Math.addExact(inventory.getAllocatedQuantity(), reservation.getQuantity()));
      inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
      inventories.save(inventory);
    } else {
      inventoryRedis.restockCommitted(inventory, reservation.getQuantity(),
        flash ? source : InventoryRedisService.SOURCE_NORMAL, false, null);
      inventory.setOnHandQuantity(
        Math.addExact(inventory.getOnHandQuantity(), reservation.getQuantity()));
      inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
      inventories.save(inventory);
    }

    reservation.setReservationStatus("RELEASED");
    reservation.setReleasedAt(Instant.now());
    reservations.save(reservation);
    movementRecorder.record(inventory.getId(), reservation.getId(), "RESTOCK",
      toAllocation ? 0 : reservation.getQuantity(),
      toAllocation ? reservation.getQuantity() : 0,
      0, reservation.getOrderId(), ctx == null ? null : ctx.campaignId(), lineId,
      "Committed order cancellation compensation",
      "restock:" + reservation.getId());
  }

  private InventoryReservationDtos.Response replay(
    InventoryReservationEntity existing,
    InventoryReservationDtos.CreateRequest request
  ) {
    if (
      !existing.getInventoryId().equals(request.inventoryId()) ||
      !existing.getOrderId().equals(request.orderId()) ||
      existing.getQuantity() != request.quantity() ||
      !request.effectiveSourceOrder().equals(existing.getSourceOrder()) ||
      !java.util.Objects.equals(existing.getFlashSaleLineId(), request.flashSaleLineId())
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
