package com.example.product_services.service;

import java.util.UUID;

/**
 * Contract implemented by the flash_sale module so the core inventory service can
 * lock and mutate per-line allocations without depending on flash_sale internals.
 */
public interface FlashSalePoolCoordinator {

  record AllocationContext(
    UUID campaignId,
    UUID lineId,
    UUID allocationId,
    UUID inventoryId,
    UUID skuId,
    long version,
    long allocatedQuantity,
    boolean campaignActive
  ) {}

  /** Locks campaign -> line -> allocation and validates reserve eligibility. */
  AllocationContext lockForReserve(UUID lineId, UUID inventoryId);

  /** Locks campaign -> line -> allocation to resolve the destination pool on release/restock. */
  AllocationContext lockForReleaseOrRestock(UUID lineId, UUID inventoryId);

  void applyReserve(UUID allocationId, long quantity);

  void applyRelease(UUID allocationId, long quantity);

  void applyClose(UUID allocationId);
}
