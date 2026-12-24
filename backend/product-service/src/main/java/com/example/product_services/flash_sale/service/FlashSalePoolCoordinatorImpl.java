package com.example.product_services.flash_sale.service;

import com.example.product_services.flash_sale.entity.*;
import com.example.product_services.flash_sale.repository.*;
import com.example.product_services.service.FlashSalePoolCoordinator;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** Lock order: campaign -> line -> allocation -> inventory (see InventoryReservationService). */
@Service
@Transactional
public class FlashSalePoolCoordinatorImpl implements FlashSalePoolCoordinator {

  private final FlashSaleRepository campaigns;
  private final FlashSaleLineRepository lines;
  private final FlashSaleAllocationRepository allocations;

  public FlashSalePoolCoordinatorImpl(
    FlashSaleRepository campaigns,
    FlashSaleLineRepository lines,
    FlashSaleAllocationRepository allocations
  ) {
    this.campaigns = campaigns;
    this.lines = lines;
    this.allocations = allocations;
  }

  @Override
  public AllocationContext lockForReserve(UUID lineId, UUID inventoryId) {
    AllocationContext ctx = lockContext(lineId, inventoryId);
    if (!ctx.campaignActive()) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Flash Sale campaign is not active");
    }
    FlashSaleLineEntity line = lines.findByIdForUpdate(lineId).orElseThrow();
    if (!"APPROVED".equals(line.getStatus())) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Flash Sale line is not approved");
    }
    return ctx;
  }

  @Override
  public AllocationContext lockForReleaseOrRestock(UUID lineId, UUID inventoryId) {
    if (lineId == null) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Flash Sale reservation has no line reference");
    }
    return lockContext(lineId, inventoryId);
  }

  @Override
  public void applyReserve(UUID allocationId, long quantity) {
    mutate(allocationId, -quantity);
  }

  @Override
  public void applyRelease(UUID allocationId, long quantity) {
    mutate(allocationId, quantity);
  }

  @Override
  public void applyClose(UUID allocationId) {
    FlashSaleAllocationEntity allocation = locked(allocationId);
    allocation.setAllocatedQuantity(0);
    allocation.setVersion(Math.addExact(allocation.getVersion(), 1));
    allocations.save(allocation);
  }

  private void mutate(UUID allocationId, long delta) {
    FlashSaleAllocationEntity allocation = locked(allocationId);
    long next = Math.addExact(allocation.getAllocatedQuantity(), delta);
    if (next < 0) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Flash Sale allocation would become negative");
    }
    allocation.setAllocatedQuantity(next);
    allocation.setVersion(Math.addExact(allocation.getVersion(), 1));
    allocations.save(allocation);
  }

  private FlashSaleAllocationEntity locked(UUID allocationId) {
    return allocations.findByIdForUpdate(allocationId).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.CONFLICT, "Flash Sale allocation not found: " + allocationId));
  }

  private AllocationContext lockContext(UUID lineId, UUID inventoryId) {
    FlashSaleLineEntity hint = lines.findById(lineId).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "Flash Sale line not found: " + lineId));
    FlashSaleEntity campaign = campaigns.findByIdForUpdate(hint.getFlashSaleId()).orElseThrow();
    FlashSaleLineEntity line = lines.findByIdForUpdate(lineId).orElseThrow();
    FlashSaleAllocationEntity allocation = allocations.findByLineIdForUpdate(lineId).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.CONFLICT, "No allocation exists for Flash Sale line: " + lineId));
    if (inventoryId != null && !allocation.getInventoryId().equals(inventoryId)) {
      throw new ResponseStatusException(HttpStatus.CONFLICT,
        "Flash Sale allocation belongs to a different inventory");
    }
    return new AllocationContext(
      campaign.getId(),
      line.getId(),
      allocation.getId(),
      allocation.getInventoryId(),
      line.getSkuId(),
      allocation.getVersion(),
      allocation.getAllocatedQuantity(),
      "ACTIVE".equals(campaign.getStatus())
    );
  }
}
