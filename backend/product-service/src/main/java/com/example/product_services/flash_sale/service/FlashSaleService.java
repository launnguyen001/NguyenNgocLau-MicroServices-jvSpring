package com.example.product_services.flash_sale.service;

import com.example.product_services.entity.InventoryEntity;
import com.example.product_services.entity.SkuEntity;
import com.example.product_services.flash_sale.dto.FlashSaleDtos;
import com.example.product_services.flash_sale.entity.*;
import com.example.product_services.flash_sale.mapper.FlashSaleMapper;
import com.example.product_services.flash_sale.repository.*;
import com.example.product_services.repository.InventoryRepository;
import com.example.product_services.repository.SkuRepository;
import com.example.product_services.service.InventoryMovementRecorder;
import com.example.product_services.service.InventoryRedisService;
import com.example.product_services.service.InventoryRedisService.AllocationState;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/**
 * Flash Sale campaign/line lifecycle and per-line allocation ledger.
 * Meaning B: approving a line earmarks registered_quantity from inventory.on_hand into
 * inventory.allocated and flash_sale_allocations. Closing a campaign reclaims the
 * unreserved allocated_quantity back into inventory.on_hand without touching reserved.
 * Lock order: campaign -> line -> allocation -> inventory.
 */
@Service
@Transactional
public class FlashSaleService {

  private final FlashSaleRepository campaigns;
  private final FlashSaleLineRepository lines;
  private final FlashSaleAllocationRepository allocations;
  private final InventoryRepository inventories;
  private final SkuRepository skus;
  private final FlashSaleMapper mapper;
  private final FlashSaleAccessGuard access;
  private final InventoryRedisService inventoryRedis;
  private final InventoryMovementRecorder movementRecorder;

  public FlashSaleService(
    FlashSaleRepository campaigns,
    FlashSaleLineRepository lines,
    FlashSaleAllocationRepository allocations,
    InventoryRepository inventories,
    SkuRepository skus,
    FlashSaleMapper mapper,
    FlashSaleAccessGuard access,
    InventoryRedisService inventoryRedis,
    InventoryMovementRecorder movementRecorder
  ) {
    this.campaigns = campaigns;
    this.lines = lines;
    this.allocations = allocations;
    this.inventories = inventories;
    this.skus = skus;
    this.mapper = mapper;
    this.access = access;
    this.inventoryRedis = inventoryRedis;
    this.movementRecorder = movementRecorder;
  }

  public FlashSaleDtos.CampaignResponse createCampaign(FlashSaleDtos.CreateCampaignRequest r) {
    access.requireAdmin();
    if (r.registrationStartAt().isAfter(r.registrationEndAt()) ||
        r.registrationEndAt().isAfter(r.saleStartAt()) ||
        r.saleStartAt().isAfter(r.saleEndAt())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
        "Campaign windows must be ordered: registration <= sale, start <= end");
    }
    return mapper.toResponse(campaigns.save(mapper.toEntity(r)));
  }

  public FlashSaleDtos.CampaignResponse openRegistration(UUID campaignId) {
    access.requireAdmin();
    FlashSaleEntity campaign = lockCampaign(campaignId);
    if (!"DRAFT".equals(campaign.getStatus())) {
      throw conflict("Only a DRAFT campaign can be opened for registration");
    }
    campaign.setStatus("OPEN");
    campaigns.save(campaign);
    return mapper.toResponse(campaign);
  }

  public FlashSaleDtos.CampaignResponse activateCampaign(UUID campaignId) {
    access.requireAdmin();
    FlashSaleEntity campaign = lockCampaign(campaignId);
    if (!"OPEN".equals(campaign.getStatus())) {
      throw conflict("Only an OPEN campaign can be activated");
    }
    if (!Instant.now().isBefore(campaign.getSaleEndAt())) {
      throw conflict("Cannot activate a campaign whose sale window has ended");
    }
    campaign.setStatus("ACTIVE");
    campaigns.save(campaign);
    return mapper.toResponse(campaign);
  }

  /**
   * Idempotent campaign close. Reclaims only unreserved allocated units; active reservations
   * remain in the reserved pool and resolve their destination pool on release/restock.
   */
  public FlashSaleDtos.CampaignResponse closeCampaign(UUID campaignId) {
    access.requireAdminOrSystem();
    FlashSaleEntity campaign = lockCampaign(campaignId);
    if ("CLOSED".equals(campaign.getStatus())) return mapper.toResponse(campaign);

    campaign.setStatus("CLOSED");
    campaign.setClosedAt(Instant.now());
    campaigns.save(campaign);

    List<FlashSaleLineEntity> campaignLines = lines.findByFlashSaleId(campaignId).stream()
      .sorted(Comparator.comparing(FlashSaleLineEntity::getId)).toList();
    for (FlashSaleLineEntity line : campaignLines) {
      FlashSaleLineEntity lockedLine = lines.findByIdForUpdate(line.getId()).orElseThrow();
      FlashSaleAllocationEntity allocation =
        allocations.findByLineIdForUpdate(lockedLine.getId()).orElse(null);
      if (allocation != null && allocation.getAllocatedQuantity() > 0) {
        long quantity = allocation.getAllocatedQuantity();
        InventoryEntity inventory = lockInventory(allocation.getInventoryId());
        if (inventory.getAllocatedQuantity() < quantity) {
          throw conflict("Inventory allocated quantity is smaller than line allocation");
        }
        inventoryRedis.closeCampaign(inventory, quantity,
          new AllocationState(lockedLine.getId(), allocation.getVersion(), quantity));
        allocation.setAllocatedQuantity(0);
        allocation.setVersion(Math.addExact(allocation.getVersion(), 1));
        allocations.save(allocation);
        inventory.setOnHandQuantity(Math.addExact(inventory.getOnHandQuantity(), quantity));
        inventory.setAllocatedQuantity(
          Math.subtractExact(inventory.getAllocatedQuantity(), quantity));
        inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
        inventories.save(inventory);
        movementRecorder.record(
          inventory.getId(), null, "CAMPAIGN_CLOSE",
          quantity, -quantity, 0,
          campaign.getId(), campaign.getId(), lockedLine.getId(),
          "Unreserved Flash Sale allocation reclaimed on campaign close",
          "campaign-close:" + campaign.getId() + ":" + lockedLine.getId()
        );
      }
      if (!"CLOSED".equals(lockedLine.getStatus())) {
        lockedLine.setStatus("CLOSED");
        lines.save(lockedLine);
      }
    }
    return mapper.toResponse(campaign);
  }

  public FlashSaleDtos.LineResponse registerLine(
    UUID campaignId, FlashSaleDtos.RegisterLineRequest r
  ) {
    FlashSaleEntity campaign = lockCampaign(campaignId);
    if (!"OPEN".equals(campaign.getStatus())) {
      throw conflict("Seller registration is only allowed while the campaign is OPEN");
    }
    Instant now = Instant.now();
    if (now.isBefore(campaign.getRegistrationStartAt()) ||
        !now.isBefore(campaign.getRegistrationEndAt())) {
      throw conflict("Campaign registration window is not open");
    }
    UUID sellerId = access.requireSellerId(r.skuId());
    SkuEntity sku = skus.findById(r.skuId()).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "SKU not found"));
    if (!"ACTIVE".equals(sku.getSkuStatus())) {
      throw conflict("SKU is not active");
    }
    if (inventories.findBySkuId(r.skuId()).isEmpty()) {
      throw conflict("No inventory exists for this SKU");
    }
    if (lines.findByFlashSaleIdAndSellerIdAndSkuId(
        campaignId, sellerId, r.skuId()).isPresent()) {
      throw conflict("This seller already registered a line for the SKU in this campaign");
    }
    FlashSaleLineEntity line = mapper.toLineEntity(campaignId, sellerId, r);
    return mapper.toLineResponse(lines.save(line), campaign.getStatus(), null);
  }

  /** Admin approval earmarks the line's registered quantity immediately (meaning B). */
  public FlashSaleDtos.LineResponse approveLine(UUID lineId) {
    access.requireAdmin();
    FlashSaleLineEntity hint = findLine(lineId);
    FlashSaleEntity campaign = lockCampaign(hint.getFlashSaleId());
    FlashSaleLineEntity line = lines.findByIdForUpdate(lineId).orElseThrow();
    if (!"PENDING".equals(line.getStatus())) {
      throw conflict("Only a PENDING line can be approved");
    }
    if (!"OPEN".equals(campaign.getStatus()) && !"ACTIVE".equals(campaign.getStatus())) {
      throw conflict("Campaign is not open for approval");
    }
    if (!Instant.now().isBefore(campaign.getSaleEndAt())) {
      throw conflict("Campaign sale window has ended");
    }
    if (allocations.findByLineId(lineId).isPresent()) {
      throw conflict("Allocation already exists for this Flash Sale line");
    }
    InventoryEntity inventory = lockInventory(
      inventories.findBySkuId(line.getSkuId())
        .orElseThrow(() -> conflict("No inventory exists for this SKU")).getId());
    long quantity = line.getRegisteredQuantity();
    if (inventory.getOnHandQuantity() < quantity) {
      throw conflict("Insufficient normal pool to earmark Flash Sale allocation");
    }

    FlashSaleAllocationEntity allocation = new FlashSaleAllocationEntity();
    allocation.setLineId(lineId);
    allocation.setInventoryId(inventory.getId());
    allocation.setAllocatedQuantity(0);
    allocation.setVersion(0);
    allocation = allocations.saveAndFlush(allocation);

    inventoryRedis.allocate(inventory, quantity, new AllocationState(lineId, 0, 0));
    allocation.setAllocatedQuantity(quantity);
    allocation.setVersion(1);
    allocations.save(allocation);
    inventory.setOnHandQuantity(Math.subtractExact(inventory.getOnHandQuantity(), quantity));
    inventory.setAllocatedQuantity(Math.addExact(inventory.getAllocatedQuantity(), quantity));
    inventory.setVersion(Math.addExact(inventory.getVersion(), 1));
    inventories.save(inventory);
    line.setStatus("APPROVED");
    line.setApprovedAt(Instant.now());
    lines.save(line);

    movementRecorder.record(
      inventory.getId(), null, "ALLOCATE",
      -quantity, quantity, 0,
      campaign.getId(), campaign.getId(), lineId,
      "Flash Sale line approved and earmarked",
      "allocate:" + lineId
    );
    return mapper.toLineResponse(line, campaign.getStatus(), allocation);
  }

  public FlashSaleDtos.LineResponse rejectLine(UUID lineId) {
    access.requireAdmin();
    FlashSaleLineEntity hint = findLine(lineId);
    lockCampaign(hint.getFlashSaleId());
    FlashSaleLineEntity line = lines.findByIdForUpdate(lineId).orElseThrow();
    if (!"PENDING".equals(line.getStatus())) {
      throw conflict("Only a PENDING line can be rejected");
    }
    line.setStatus("REJECTED");
    lines.save(line);
    return mapper.toLineResponse(line,
      campaigns.findById(hint.getFlashSaleId()).orElseThrow().getStatus(), null);
  }

  /** Advisory check for Order checkout; reserve re-validates everything under row locks. */
  @Transactional(readOnly = true)
  public FlashSaleDtos.LineValidationResponse validateLineForOrder(
    FlashSaleDtos.LineValidationRequest r
  ) {
    FlashSaleLineEntity line = findLine(r.lineId());
    FlashSaleEntity campaign = campaigns.findById(line.getFlashSaleId()).orElseThrow();
    FlashSaleAllocationEntity allocation = allocations.findByLineId(line.getId()).orElse(null);
    if (!"ACTIVE".equals(campaign.getStatus()) ||
        !"APPROVED".equals(line.getStatus()) ||
        allocation == null ||
        !line.getSkuId().equals(r.skuId()) ||
        !line.getSellerId().equals(r.sellerId()) ||
        allocation.getAllocatedQuantity() < r.quantity()) {
      throw conflict("Flash Sale line is not available for this order");
    }
    return new FlashSaleDtos.LineValidationResponse(
      campaign.getId(), line.getId(), allocation.getInventoryId(),
      line.getSkuId(), line.getSellerId(), line.getSalePrice(), line.getCurrency(),
      allocation.getAllocatedQuantity(), true
    );
  }

  @Transactional(readOnly = true)
  public FlashSaleDtos.CampaignResponse getCampaign(UUID id) {
    return mapper.toResponse(campaigns.findById(id).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "Flash Sale campaign not found")));
  }

  @Transactional(readOnly = true)
  public Page<FlashSaleDtos.CampaignResponse> listCampaigns(Pageable pageable) {
    return campaigns.findAll(pageable).map(mapper::toResponse);
  }

  @Transactional(readOnly = true)
  public FlashSaleDtos.LineResponse getLine(UUID id) {
    FlashSaleLineEntity line = findLine(id);
    String campaignStatus = campaigns.findById(line.getFlashSaleId())
      .orElseThrow().getStatus();
    return mapper.toLineResponse(line, campaignStatus, allocations.findByLineId(id).orElse(null));
  }

  @Transactional(readOnly = true)
  public List<FlashSaleDtos.LineResponse> listCampaignLines(UUID campaignId) {
    String campaignStatus = getCampaign(campaignId).status();
    return lines.findByFlashSaleId(campaignId).stream()
      .map(line -> mapper.toLineResponse(line, campaignStatus,
        allocations.findByLineId(line.getId()).orElse(null)))
      .toList();
  }

  @Transactional(readOnly = true)
  public List<FlashSaleDtos.LineResponse> listSellerLines(UUID sellerId) {
    access.requireSellerOwnership(sellerId);
    return lines.findBySellerIdOrderByCreatedAtDesc(sellerId).stream()
      .map(line -> mapper.toLineResponse(line,
        campaigns.findById(line.getFlashSaleId()).orElseThrow().getStatus(),
        allocations.findByLineId(line.getId()).orElse(null)))
      .toList();
  }

  private FlashSaleEntity lockCampaign(UUID id) {
    return campaigns.findByIdForUpdate(id).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "Flash Sale campaign not found"));
  }

  private FlashSaleLineEntity findLine(UUID id) {
    return lines.findById(id).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "Flash Sale line not found"));
  }

  private InventoryEntity lockInventory(UUID id) {
    return inventories.findByIdForUpdate(id).orElseThrow(() ->
      new ResponseStatusException(HttpStatus.NOT_FOUND, "Inventory not found"));
  }

  private ResponseStatusException conflict(String message) {
    return new ResponseStatusException(HttpStatus.CONFLICT, message);
  }
}
