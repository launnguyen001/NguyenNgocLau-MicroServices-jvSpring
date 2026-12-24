package com.example.product_services.flash_sale.service;

import com.example.product_services.flash_sale.repository.FlashSaleRepository;
import java.time.Instant;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/**
 * Reclaims unreserved allocated stock when a Flash Sale campaign reaches sale_end_at.
 * Each campaign close runs in its own transaction: a failure rolls back the status transition
 * and the next poll retries safely.
 */
@Component
public class FlashSaleCloseScheduler {

  private static final Logger log = LoggerFactory.getLogger(FlashSaleCloseScheduler.class);

  private final FlashSaleRepository campaigns;
  private final FlashSaleService flashSales;

  public FlashSaleCloseScheduler(FlashSaleRepository campaigns, FlashSaleService flashSales) {
    this.campaigns = campaigns;
    this.flashSales = flashSales;
  }

  @Scheduled(fixedDelayString = "${app.flash-sale.close-poll-ms:30000}")
  public void closeDueCampaigns() {
    for (var campaign : campaigns.findDueForClose(Instant.now())) {
      try {
        flashSales.closeCampaign(campaign.getId());
      } catch (RuntimeException ex) {
        log.error("Failed to close Flash Sale campaign {}", campaign.getId(), ex);
      }
    }
  }
}
