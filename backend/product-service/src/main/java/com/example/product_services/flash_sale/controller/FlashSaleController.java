package com.example.product_services.flash_sale.controller;

import com.example.product_services.flash_sale.dto.FlashSaleDtos;
import com.example.product_services.flash_sale.service.FlashSaleService;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.List;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
public class FlashSaleController {

  private final FlashSaleService service;

  public FlashSaleController(FlashSaleService service) {
    this.service = service;
  }

  @PostMapping("/api/v1/admin/flash-sale/campaigns")
  public ResponseEntity<FlashSaleDtos.CampaignResponse> createCampaign(
    @Valid @RequestBody FlashSaleDtos.CreateCampaignRequest r
  ) {
    var created = service.createCampaign(r);
    return ResponseEntity.created(URI.create("/api/v1/flash-sale/campaigns/" + created.id()))
      .body(created);
  }

  @PostMapping("/api/v1/admin/flash-sale/campaigns/{id}/open")
  public FlashSaleDtos.CampaignResponse openRegistration(@PathVariable UUID id) {
    return service.openRegistration(id);
  }

  @PostMapping("/api/v1/admin/flash-sale/campaigns/{id}/activate")
  public FlashSaleDtos.CampaignResponse activate(@PathVariable UUID id) {
    return service.activateCampaign(id);
  }

  @PostMapping("/api/v1/admin/flash-sale/campaigns/{id}/close")
  public FlashSaleDtos.CampaignResponse close(@PathVariable UUID id) {
    return service.closeCampaign(id);
  }

  @GetMapping("/api/v1/admin/flash-sale/campaigns")
  public Page<FlashSaleDtos.CampaignResponse> adminCampaigns(
    @PageableDefault(size = 20) Pageable pageable
  ) {
    return service.listCampaigns(pageable);
  }

  @PostMapping("/api/v1/admin/flash-sale/lines/{id}/approve")
  public FlashSaleDtos.LineResponse approve(@PathVariable UUID id) {
    return service.approveLine(id);
  }

  @PostMapping("/api/v1/admin/flash-sale/lines/{id}/reject")
  public FlashSaleDtos.LineResponse reject(@PathVariable UUID id) {
    return service.rejectLine(id);
  }

  @PostMapping("/api/v1/seller/flash-sale/campaigns/{id}/lines")
  public ResponseEntity<FlashSaleDtos.LineResponse> registerLine(
    @PathVariable UUID id,
    @Valid @RequestBody FlashSaleDtos.RegisterLineRequest r
  ) {
    var created = service.registerLine(id, r);
    return ResponseEntity.created(URI.create("/api/v1/flash-sale/lines/" + created.id()))
      .body(created);
  }

  @GetMapping("/api/v1/seller/flash-sale/lines")
  public List<FlashSaleDtos.LineResponse> sellerLines(@RequestParam UUID sellerId) {
    return service.listSellerLines(sellerId);
  }

  @GetMapping("/api/v1/flash-sale/campaigns")
  public Page<FlashSaleDtos.CampaignResponse> campaigns(
    @PageableDefault(size = 20) Pageable pageable
  ) {
    return service.listCampaigns(pageable);
  }

  @GetMapping("/api/v1/flash-sale/campaigns/{id}")
  public FlashSaleDtos.CampaignResponse campaign(@PathVariable UUID id) {
    return service.getCampaign(id);
  }

  @GetMapping("/api/v1/flash-sale/campaigns/{id}/lines")
  public List<FlashSaleDtos.LineResponse> campaignLines(@PathVariable UUID id) {
    return service.listCampaignLines(id);
  }

  @GetMapping("/api/v1/flash-sale/lines/{id}")
  public FlashSaleDtos.LineResponse line(@PathVariable UUID id) {
    return service.getLine(id);
  }

  @PostMapping("/api/v1/flash-sale/lines/validate")
  public FlashSaleDtos.LineValidationResponse validateLine(
    @Valid @RequestBody FlashSaleDtos.LineValidationRequest r
  ) {
    return service.validateLineForOrder(r);
  }
}
