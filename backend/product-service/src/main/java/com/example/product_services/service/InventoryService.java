package com.example.product_services.service;

import com.example.product_services.dto.InventoryDtos;
import com.example.product_services.entity.*;
import com.example.product_services.mapper.InventoryMapper;
import com.example.product_services.repository.*;
import java.util.*;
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

  public InventoryService(
    InventoryRepository i,
    InventoryMovementRepository m,
    SkuRepository s,
    InventoryMapper mapper
  ) {
    inventories = i;
    movements = m;
    skus = s;
    this.mapper = mapper;
  }

  public InventoryDtos.Response create(InventoryDtos.CreateRequest r) {
    if (!skus.existsById(r.skuId())) throw new ResponseStatusException(
      HttpStatus.NOT_FOUND,
      "SKU not found: " + r.skuId()
    );
    if (
      inventories.findBySkuId(r.skuId()).isPresent()
    ) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Inventory already exists for this SKU"
    );
    return mapper.toResponse(inventories.save(mapper.toEntity(r)));
  }

  @Transactional(readOnly = true)
  public InventoryDtos.Response get(UUID id) {
    return mapper.toResponse(find(id));
  }

  @Transactional(readOnly = true)
  public List<InventoryDtos.Response> list() {
    return inventories.findAll().stream().map(mapper::toResponse).toList();
  }

  @Transactional(readOnly = true)
  public List<InventoryDtos.MovementResponse> movements(UUID id) {
    find(id);
    return movements
      .findByInventoryIdOrderByCreatedAtDesc(id)
      .stream()
      .map(mapper::toMovementResponse)
      .toList();
  }

  public InventoryDtos.Response adjust(
    UUID id,
    InventoryDtos.AdjustmentRequest r
  ) {
    if (r.onHandDelta() == 0) throw new ResponseStatusException(
      HttpStatus.BAD_REQUEST,
      "onHandDelta must not be zero"
    );
    var prior = movements.findByIdempotencyKey(r.idempotencyKey());
    if (prior.isPresent()) {
      InventoryMovementEntity m = prior.get();
      if (
        !m.getInventoryId().equals(id) || m.getOnHandDelta() != r.onHandDelta()
      ) throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Idempotency key was already used for a different adjustment"
      );
      return mapper.toResponse(find(id));
    }
    InventoryEntity e = inventories
      .findByIdForUpdate(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Inventory not found: " + id
        )
      );
    long next = e.getOnHandQuantity() + r.onHandDelta();
    if (next < e.getReservedQuantity()) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Adjustment would reduce on-hand stock below reserved quantity"
    );
    e.setOnHandQuantity(next);
    e.setVersion(e.getVersion() + 1);
    inventories.save(e);
    InventoryMovementEntity m = new InventoryMovementEntity();
    m.setInventoryId(id);
    m.setMovementType("ADJUSTMENT");
    m.setOnHandDelta(r.onHandDelta());
    m.setReservedDelta(0);
    m.setReason(r.reason());
    m.setIdempotencyKey(r.idempotencyKey());
    movements.save(m);
    return mapper.toResponse(e);
  }

  private InventoryEntity find(UUID id) {
    return inventories
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Inventory not found: " + id
        )
      );
  }
}
