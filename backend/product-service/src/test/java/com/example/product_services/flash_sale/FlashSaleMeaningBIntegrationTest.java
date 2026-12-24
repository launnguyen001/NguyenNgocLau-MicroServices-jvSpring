package com.example.product_services.flash_sale;

import com.example.product_services.dto.InventoryDtos;
import com.example.product_services.dto.InventoryReservationDtos;
import com.example.product_services.event.consumer.InventoryReservationCommandConsumer;
import com.example.product_services.flash_sale.dto.FlashSaleDtos;
import com.example.product_services.flash_sale.service.FlashSaleService;
import com.example.product_services.service.InventoryReservationService;
import com.example.product_services.service.InventoryService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@Transactional
class FlashSaleMeaningBIntegrationTest {

  @Autowired FlashSaleService flashSales;
  @Autowired InventoryReservationService reservations;
  @Autowired InventoryService inventoryService;
  @Autowired InventoryReservationCommandConsumer consumer;
  @Autowired JdbcTemplate jdbc;
  @Autowired StringRedisTemplate redis;
  @PersistenceContext EntityManager em;

  private UUID skuId;
  private UUID inventoryId;
  private UUID sellerId;
  private UUID campaignId;
  private UUID lineId;

  @BeforeEach
  void seed() {
    SecurityContextHolder.getContext().setAuthentication(
      new TestingAuthenticationToken("admin", "n/a", List.of(new SimpleGrantedAuthority("ROLE_ADMIN")))
    );
    cleanRedis();
    sellerId = UUID.randomUUID();
    UUID brandId = UUID.randomUUID();
    UUID categoryId = UUID.randomUUID();
    UUID productId = UUID.randomUUID();
    UUID listingId = UUID.randomUUID();
    skuId = UUID.randomUUID();
    inventoryId = UUID.randomUUID();
    String suffix = UUID.randomUUID().toString().substring(0, 8);

    jdbc.update("insert into brands (id,name,slug,approval_status) values (?,?,?,'APPROVED')",
      brandId, "Brand " + suffix, "brand-" + suffix);
    jdbc.update("insert into categories (id,name,slug,approval_status) values (?,?,?,'APPROVED')",
      categoryId, "Category " + suffix, "category-" + suffix);
    jdbc.update("insert into products (id,brand_id,category_id,name,slug,approval_status) values (?,?,?,?,?,'APPROVED')",
      productId, brandId, categoryId, "Product " + suffix, "product-" + suffix);
    jdbc.update("insert into product_listings (id,product_id,seller_id,listing_status) values (?,?,?,'APPROVED')",
      listingId, productId, sellerId);
    jdbc.update("insert into skus (id,listing_id,seller_sku,price,currency,sku_status) values (?,?,?,?, 'VND','ACTIVE')",
      skuId, listingId, "SKU-" + suffix, new BigDecimal("100000.0000"));
    jdbc.update("insert into inventories (id,sku_id,on_hand_quantity,allocated_quantity,reserved_quantity,version) values (?,?,?,?,?,?)",
      inventoryId, skuId, 100L, 0L, 0L, 0L);
  }

  @AfterEach
  void clear() {
    SecurityContextHolder.clearContext();
    cleanRedis();
  }

  private void cleanRedis() {
    var keys = redis.keys("product:inventory:{*}:stock");
    if (keys != null && !keys.isEmpty()) redis.delete(keys);
    var allocKeys = redis.keys("product:flash-allocation:{*}");
    if (allocKeys != null && !allocKeys.isEmpty()) redis.delete(allocKeys);
  }

  private void createOpenCampaignAndApprovedLine(long quantity) {
    Instant now = Instant.now();
    var campaign = flashSales.createCampaign(new FlashSaleDtos.CreateCampaignRequest(
      "Sale " + UUID.randomUUID(), now.minusSeconds(60), now.plusSeconds(10),
      now.plusSeconds(10), now.plusSeconds(3600)));
    campaignId = campaign.id();
    flashSales.openRegistration(campaignId);
    var line = flashSales.registerLine(campaignId, new FlashSaleDtos.RegisterLineRequest(
      skuId, quantity, new BigDecimal("50000.0000"), "VND"));
    lineId = line.id();
    flashSales.approveLine(lineId);
    flashSales.activateCampaign(campaignId);
  }

  private void assertPools(long onHand, long allocated, long reserved) {
    em.flush();
    em.clear();
    var row = jdbc.queryForMap(
      "select on_hand_quantity, allocated_quantity, reserved_quantity from inventories where id=?",
      inventoryId);
    assertThat(((Number) row.get("on_hand_quantity")).longValue()).isEqualTo(onHand);
    assertThat(((Number) row.get("allocated_quantity")).longValue()).isEqualTo(allocated);
    assertThat(((Number) row.get("reserved_quantity")).longValue()).isEqualTo(reserved);

    Map<Object, Object> hash = redis.opsForHash().entries("product:inventory:{" + inventoryId + "}:stock");
    assertThat(Long.parseLong(String.valueOf(hash.get("on_hand")))).isEqualTo(onHand);
    assertThat(Long.parseLong(String.valueOf(hash.get("allocated")))).isEqualTo(allocated);
    assertThat(Long.parseLong(String.valueOf(hash.get("reserved")))).isEqualTo(reserved);
    assertThat(Long.parseLong(String.valueOf(hash.get("version"))))
      .isEqualTo(((Number) jdbc.queryForObject("select version from inventories where id=?", Long.class, inventoryId)).longValue());
  }

  private void assertMovementInvariant() {
    em.flush();
    em.clear();
    List<Map<String, Object>> movements = jdbc.queryForList(
      "select movement_type, on_hand_delta, allocated_delta, reserved_delta from inventory_movements where inventory_id=?",
      inventoryId);
    assertThat(movements).isNotEmpty();
    for (var m : movements) {
      long onHandDelta = ((Number) m.get("on_hand_delta")).longValue();
      long allocatedDelta = ((Number) m.get("allocated_delta")).longValue();
      long reservedDelta = ((Number) m.get("reserved_delta")).longValue();
      long sum = onHandDelta + allocatedDelta + reservedDelta;
      String type = (String) m.get("movement_type");
      long expected = switch (type) {
        case "ALLOCATE", "RESERVE", "RELEASE", "CAMPAIGN_CLOSE" -> 0L;
        // Meaning B commit only decreases reserved; on_hand and allocated never move.
        case "COMMIT" -> {
          assertThat(onHandDelta).as("COMMIT on_hand_delta").isZero();
          assertThat(allocatedDelta).as("COMMIT allocated_delta").isZero();
          yield reservedDelta;
        }
        default -> sum;
      };
      assertThat(sum).as("delta sum for %s", type).isEqualTo(expected);
    }
  }

  @Test
  void approveEarmarksImmediatelyAndRegisteredQuantityStaysConstant() {
    createOpenCampaignAndApprovedLine(10);
    assertPools(90, 10, 0);
    assertThat(jdbc.queryForObject("select registered_quantity from flash_sale_lines where id=?",
      Long.class, lineId)).isEqualTo(10L);
    assertThat(jdbc.queryForObject("select allocated_quantity from flash_sale_allocations where line_id=?",
      Long.class, lineId)).isEqualTo(10L);
    em.flush();
    em.clear();
    var movement = jdbc.queryForMap("select * from inventory_movements where inventory_id=?", inventoryId);
    assertThat(movement.get("movement_type")).isEqualTo("ALLOCATE");
    assertThat(movement.get("on_hand_delta")).isEqualTo(-10L);
    assertThat(movement.get("allocated_delta")).isEqualTo(10L);
    assertThat(movement.get("reserved_delta")).isEqualTo(0L);
    assertThat(movement.get("idempotency_key")).isEqualTo("allocate:" + lineId);
    assertMovementInvariant();
  }

  @Test
  void normalReserveCannotConsumeAllocatedPoolAndCommitNeverTouchesOnHand() {
    createOpenCampaignAndApprovedLine(10);
    // Reserve all 90 normal units first; remaining 10 are earmarked for the sale.
    var normal = reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 90, "normal-" + UUID.randomUUID(), "NORMAL", null));
    assertPools(0, 10, 90);
    assertThatThrownBy(() -> reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 1, "normal-fail-" + UUID.randomUUID(), "NORMAL", null)))
      .isInstanceOf(ResponseStatusException.class);

    var flash = reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 10, "flash-" + UUID.randomUUID(), "FLASH_SALE", lineId));
    assertPools(0, 0, 100);
    assertThat(jdbc.queryForObject("select allocated_quantity from flash_sale_allocations where line_id=?",
      Long.class, lineId)).isEqualTo(0L);

    reservations.commitAll(List.of(normal.id(), flash.id()));
    assertPools(0, 0, 0);
    assertMovementInvariant();
  }

  @Test
  void flashReleaseActiveReturnsToAllocationAndAfterCloseReturnsToOnHand() {
    createOpenCampaignAndApprovedLine(10);
    var activeRes = reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 10, "flash-" + UUID.randomUUID(), "FLASH_SALE", lineId));
    assertPools(90, 0, 10);
    reservations.release(activeRes.id());
    assertPools(90, 10, 0);
    assertThat(jdbc.queryForObject("select allocated_quantity from flash_sale_allocations where line_id=?",
      Long.class, lineId)).isEqualTo(10L);

    var closedRes = reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 10, "flash2-" + UUID.randomUUID(), "FLASH_SALE", lineId));
    flashSales.closeCampaign(campaignId);
    assertPools(90, 0, 10);
    reservations.release(closedRes.id());
    assertPools(100, 0, 0);
    assertMovementInvariant();
  }

  @Test
  void closeIsIdempotentAndReclaimsOnlyUnreservedAllocation() {
    createOpenCampaignAndApprovedLine(10);
    var res = reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 6, "flash-" + UUID.randomUUID(), "FLASH_SALE", lineId));
    assertPools(90, 4, 6);

    flashSales.closeCampaign(campaignId);
    assertPools(94, 0, 6);
    flashSales.closeCampaign(campaignId);
    assertPools(94, 0, 6);
    assertThat(jdbc.queryForObject(
      "select count(*) from inventory_movements where movement_type='CAMPAIGN_CLOSE'", Integer.class))
      .isEqualTo(1);

    reservations.release(res.id());
    assertPools(100, 0, 0);
    assertMovementInvariant();
  }

  @Test
  void flashReserveUsesOnlyItsLineAllocationAndRespectsRegisteredQuantity() {
    createOpenCampaignAndApprovedLine(10);
    assertThatThrownBy(() -> reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 11, "flash-over-" + UUID.randomUUID(), "FLASH_SALE", lineId)))
      .isInstanceOf(ResponseStatusException.class);
    assertPools(90, 10, 0);

    var flash = reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 10, "flash-full-" + UUID.randomUUID(), "FLASH_SALE", lineId));
    assertThat(flash.quantity()).isEqualTo(10L);
    assertPools(90, 0, 10);
    assertThatThrownBy(() -> reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 1, "flash-empty-" + UUID.randomUUID(), "FLASH_SALE", lineId)))
      .isInstanceOf(ResponseStatusException.class);
    assertPools(90, 0, 10);
    assertMovementInvariant();
  }

  @Test
  void reserveAfterCampaignCloseIsRejected() {
    createOpenCampaignAndApprovedLine(10);
    flashSales.closeCampaign(campaignId);
    assertPools(100, 0, 0);
    assertThatThrownBy(() -> reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 1, "flash-after-close-" + UUID.randomUUID(), "FLASH_SALE", lineId)))
      .isInstanceOf(ResponseStatusException.class);
    assertPools(100, 0, 0);

    var campaign = flashSales.getCampaign(campaignId);
    assertThat(campaign.status()).isEqualTo("CLOSED");
    assertMovementInvariant();
  }

  @Test
  void adjustmentInvalidatesRedisSoNextLuaRebuildsFromPostgres() {
    createOpenCampaignAndApprovedLine(10);
    assertPools(90, 10, 0);
    assertThat(inventoryService.adjust(inventoryId,
      new InventoryDtos.AdjustmentRequest(5L, "restock", "adj-" + UUID.randomUUID())).onHandQuantity())
      .isEqualTo(95L);
    assertThat(redis.hasKey("product:inventory:{" + inventoryId + "}:stock")).isFalse();
    reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 3, "normal-after-adj-" + UUID.randomUUID(), "NORMAL", null));
    assertPools(92, 10, 3);
    assertMovementInvariant();
  }

  @Test
  void staleRedisStateIsRebuiltFromPostgresBeforeApplyingDelta() {
    createOpenCampaignAndApprovedLine(10);
    redis.opsForHash().put("product:inventory:{" + inventoryId + "}:stock", "on_hand", "9999");
    redis.opsForHash().put("product:inventory:{" + inventoryId + "}:stock", "version", "-1");
    reservations.reserve(new InventoryReservationDtos.CreateRequest(
      inventoryId, UUID.randomUUID(), 5, "normal-" + UUID.randomUUID(), "NORMAL", null));
    assertPools(85, 10, 5);
    assertMovementInvariant();
  }

  @Test
  void duplicateKafkaCommandIdIsIgnoredByInbox() throws Exception {
    createOpenCampaignAndApprovedLine(10);
    String payload = """
      {"payload":{
        "commandId":"%s","sagaId":"%s","masterOrderId":"%s","sellerOrderId":"%s",
        "inventoryId":"%s","skuId":"%s","quantity":4,"idempotencyKey":"%s",
        "sourceOrder":"FLASH_SALE","flashSaleLineId":"%s"}}
      """.formatted(UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(),
        inventoryId, skuId, "cmd-idem-" + UUID.randomUUID(), lineId);
    consumer.reserve(payload);
    consumer.reserve(payload);
    assertPools(90, 6, 4);
    assertThat(jdbc.queryForObject(
      "select count(*) from inventory_movements where inventory_id=? and movement_type='RESERVE'",
      Integer.class, inventoryId)).isEqualTo(1);
    assertMovementInvariant();
  }
}
