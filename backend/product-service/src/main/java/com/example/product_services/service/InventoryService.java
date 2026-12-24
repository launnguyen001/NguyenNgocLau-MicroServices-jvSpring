package com.example.product_services.service;

import com.example.product_services.dto.InventoryDtos;
import com.example.product_services.entity.*;
import com.example.product_services.mapper.InventoryMapper;
import com.example.product_services.repository.*;
import java.util.List;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class InventoryService {

  private final InventoryRepository inventories;
  private final InventoryMovementRepository movements;
  private final SkuRepository skus;
  private final InventoryMapper mapper;
  private final SellerOwnershipGuard ownership;
  private final InventoryRedisService inventoryRedis;

  public InventoryService(
    InventoryRepository inventories,
    InventoryMovementRepository movements,
    SkuRepository skus,
    InventoryMapper mapper,
    SellerOwnershipGuard ownership,
    InventoryRedisService inventoryRedis
  ) {
    this.inventories = inventories;
    this.movements = movements;
    this.skus = skus;
    this.mapper = mapper;
    this.ownership = ownership;
    this.inventoryRedis = inventoryRedis;
  }

  public InventoryDtos.Response create(InventoryDtos.CreateRequest request) {
    ownership.requireCanManageSku(request.skuId(), "inventory:adjust");
    if (!skus.existsById(request.skuId())) throw notFound("SKU not found: " + request.skuId());
    if (inventories.findBySkuId(request.skuId()).isPresent()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Inventory already exists for this SKU");
    }
    InventoryEntity inventory = mapper.toEntity(request);
    inventory.setOnHandQuantity(request.initialOnHand() == null ? 0 : request.initialOnHand());
    inventory.setVersion(inventory.getOnHandQuantity() > 0 ? 1 : 0);
    InventoryEntity saved = inventories.save(inventory);
    if (saved.getOnHandQuantity() > 0) {
      InventoryMovementEntity opening = new InventoryMovementEntity();
      opening.setInventoryId(saved.getId());
      opening.setMovementType("ADJUSTMENT");
      opening.setOnHandDelta(saved.getOnHandQuantity());
      opening.setAllocatedDelta(0);
      opening.setReservedDelta(0);
      opening.setReferenceType("OPENING_STOCK");
      opening.setReason(request.reason() == null || request.reason().isBlank()
        ? "Tồn kho ban đầu" : request.reason().trim());
      opening.setIdempotencyKey("opening:" + saved.getId());
      movements.save(opening);
    }
    return mapper.toResponse(saved);
  }

  @Transactional(readOnly = true)
  public InventoryDtos.Response get(UUID id) {
    InventoryEntity inventory = find(id);
    ownership.requireCanManageSku(inventory.getSkuId(), "inventory:read");
    return mapper.toResponse(inventory);
  }

  @Transactional(readOnly = true)
  public InventoryDtos.Response getBySkuId(UUID skuId) {
    InventoryEntity inventory = inventories.findBySkuId(skuId).orElseThrow(() -> notFound("Inventory not found for SKU: " + skuId));
    if (!ownership.isInventoryService()) ownership.requireCanManageSku(skuId, "inventory:read");
    return mapper.toResponse(inventory);
  }

  @Transactional(readOnly = true)
  public List<InventoryDtos.Response> list() {
    if (!ownership.isAdministrator()) {
      throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Admin access is required; sellers must use /mine");
    }
    return inventories.findAll().stream().map(mapper::toResponse).toList();
  }

  @Transactional(readOnly = true)
  public List<InventoryDtos.Response> listMine() {
    if (ownership.isAdministrator()) return list();
    if (!ownership.isSeller()) throw new ResponseStatusException(HttpStatus.FORBIDDEN, "Seller access is required");
    List<UUID> sellerIds = ownership.activeSellerIdsWithPermission("inventory:read");
    if (sellerIds.isEmpty()) return List.of();
    return inventories.findAllForSellerIds(sellerIds).stream().map(mapper::toResponse).toList();
  }

  @Transactional(readOnly = true)
  public List<InventoryDtos.MovementResponse> movements(UUID id) {
    InventoryEntity inventory = find(id);
    ownership.requireCanManageSku(inventory.getSkuId(), "inventory:read");
    return movements.findByInventoryIdOrderByCreatedAtDesc(id).stream()
      .map(mapper::toMovementResponse).toList();
  }

  public InventoryDtos.Response adjust(UUID id, InventoryDtos.AdjustmentRequest request) {
    InventoryEntity inventory = inventories.findByIdForUpdate(id)
      .orElseThrow(() -> notFound("Inventory not found: " + id));
    if (!ownership.isInventoryService()) ownership.requireCanManageSku(inventory.getSkuId(), "inventory:adjust");
    if (request.onHandDelta() == 0) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "onHandDelta must not be zero");
    }
    String idempotencyKey = request.idempotencyKey().trim();
    var prior = movements.findByIdempotencyKey(idempotencyKey);
    if (prior.isPresent()) {
      InventoryMovementEntity movement = prior.get();
      if (!movement.getInventoryId().equals(id) || movement.getOnHandDelta() != request.onHandDelta()) {
        throw new ResponseStatusException(HttpStatus.CONFLICT,
          "Idempotency key was already used for a different adjustment");
      }
      return mapper.toResponse(inventory);
    }

    long next;
    try { next = Math.addExact(inventory.getOnHandQuantity(), request.onHandDelta()); }
    catch (ArithmeticException ex) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Inventory quantity overflow");
    }
    // Meaning B: on_hand is the normal pool, disjoint from allocated and reserved.
    if (next < 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
        "Adjustment would reduce normal on-hand stock below zero");
    }
    inventory.setOnHandQuantity(next);
    inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
    inventories.save(inventory);
    inventoryRedis.invalidate(inventory);

    InventoryMovementEntity movement = new InventoryMovementEntity();
    movement.setInventoryId(id);
    movement.setMovementType("ADJUSTMENT");
    movement.setOnHandDelta(request.onHandDelta());
    movement.setAllocatedDelta(0);
    movement.setReservedDelta(0);
    movement.setReason(request.reason().trim());
    movement.setIdempotencyKey(idempotencyKey);
    movements.save(movement);
    return mapper.toResponse(inventory);
  }

  private InventoryEntity find(UUID id) {
    return inventories.findById(id).orElseThrow(() -> notFound("Inventory not found: " + id));
  }

  private ResponseStatusException notFound(String message) {
    return new ResponseStatusException(HttpStatus.NOT_FOUND, message);
  }
}
