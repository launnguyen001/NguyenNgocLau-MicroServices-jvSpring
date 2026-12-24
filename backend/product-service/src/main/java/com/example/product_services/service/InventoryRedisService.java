package com.example.product_services.service;

import com.example.product_services.entity.InventoryEntity;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

/**
 * Executes version-checked Redis Lua scripts against the PostgreSQL-authoritative inventory aggregate.
 * Meaning B: on_hand, allocated and reserved are disjoint pools; physical = on_hand + allocated + reserved.
 */
@Service
public class InventoryRedisService {

  private static final String STOCK_KEY_PREFIX = "product:inventory:{";
  private static final String STOCK_KEY_SUFFIX = "}:stock";
  private static final String ALLOCATION_KEY_PREFIX = "product:flash-allocation:{";
  private static final String ALLOCATION_KEY_SUFFIX = "}:allocation";

  public static final String SOURCE_NORMAL = "NORMAL";
  public static final String SOURCE_FLASH_SALE = "FLASH_SALE";

  /** Snapshot of the locked Flash Sale allocation row passed to Lua for rebuild/version checks. */
  public record AllocationState(UUID lineId, long version, long allocatedQuantity) {}

  private final StringRedisTemplate redis;
  private final RedisScript<Long> reserveStockScript;
  private final RedisScript<Long> releaseStockScript;
  private final RedisScript<Long> confirmStockScript;
  private final RedisScript<Long> restockCommittedScript;
  private final RedisScript<Long> allocateStockScript;
  private final RedisScript<Long> closeCampaignStockScript;

  public InventoryRedisService(
    StringRedisTemplate redis,
    @Qualifier("reserveStockScript") RedisScript<Long> reserveStockScript,
    @Qualifier("releaseStockScript") RedisScript<Long> releaseStockScript,
    @Qualifier("confirmStockScript") RedisScript<Long> confirmStockScript,
    @Qualifier("restockCommittedScript") RedisScript<Long> restockCommittedScript,
    @Qualifier("allocateStockScript") RedisScript<Long> allocateStockScript,
    @Qualifier("closeCampaignStockScript") RedisScript<Long> closeCampaignStockScript
  ) {
    this.redis = redis;
    this.reserveStockScript = reserveStockScript;
    this.releaseStockScript = releaseStockScript;
    this.confirmStockScript = confirmStockScript;
    this.restockCommittedScript = restockCommittedScript;
    this.allocateStockScript = allocateStockScript;
    this.closeCampaignStockScript = closeCampaignStockScript;
  }

  public void reserve(InventoryEntity inventory, long quantity) {
    reserve(inventory, quantity, SOURCE_NORMAL, false, null);
  }

  public void reserve(
    InventoryEntity inventory,
    long quantity,
    String sourceOrder,
    boolean campaignActive,
    AllocationState allocation
  ) {
    boolean flash = SOURCE_FLASH_SALE.equals(sourceOrder);
    requireFlashAllocation(flash, allocation);
    List<String> args = commonArgs(inventory, quantity);
    args.add(sourceOrder);
    args.add(flag(campaignActive));
    args.add(Long.toString(flash ? allocation.version() : 0L));
    args.add(Long.toString(flash ? allocation.allocatedQuantity() : 0L));
    Long result = redis.execute(reserveStockScript, keys(inventory, flash ? allocation : null), args.toArray());
    if (result == null || result == 0L) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient available stock");
    }
    if (result != 1L) throw inconsistent("reserve");
  }

  public void release(InventoryEntity inventory, long quantity) {
    release(inventory, quantity, SOURCE_NORMAL, false, null);
  }

  public void release(
    InventoryEntity inventory,
    long quantity,
    String sourceOrder,
    boolean campaignClosed,
    AllocationState allocation
  ) {
    boolean flash = SOURCE_FLASH_SALE.equals(sourceOrder);
    boolean toAllocation = flash && !campaignClosed;
    requireFlashAllocation(toAllocation, allocation);
    List<String> args = commonArgs(inventory, quantity);
    args.add(sourceOrder);
    args.add(flag(campaignClosed));
    args.add(Long.toString(toAllocation ? allocation.version() : 0L));
    args.add(Long.toString(toAllocation ? allocation.allocatedQuantity() : 0L));
    requireSuccess(
      redis.execute(releaseStockScript, keys(inventory, toAllocation ? allocation : null), args.toArray()),
      "release"
    );
  }

  public void confirm(InventoryEntity inventory, long quantity) {
    requireSuccess(
      redis.execute(confirmStockScript, keys(inventory, null), commonArgs(inventory, quantity).toArray()),
      "confirm"
    );
  }

  public void restockCommitted(InventoryEntity inventory, long quantity) {
    restockCommitted(inventory, quantity, SOURCE_NORMAL, false, null);
  }

  public void restockCommitted(
    InventoryEntity inventory,
    long quantity,
    String sourceOrder,
    boolean campaignActive,
    AllocationState allocation
  ) {
    boolean flash = SOURCE_FLASH_SALE.equals(sourceOrder);
    boolean toAllocation = flash && campaignActive;
    requireFlashAllocation(toAllocation, allocation);
    List<String> args = commonArgs(inventory, quantity);
    args.add(sourceOrder);
    args.add(flag(campaignActive));
    args.add(Long.toString(toAllocation ? allocation.version() : 0L));
    args.add(Long.toString(toAllocation ? allocation.allocatedQuantity() : 0L));
    requireSuccess(
      redis.execute(restockCommittedScript, keys(inventory, toAllocation ? allocation : null), args.toArray()),
      "committed restock"
    );
  }

  /**
   * Invalidate the stock hash after a non-Lua write (e.g. stock adjustment). The next Lua
   * script sees a version mismatch and rebuilds from the locked PostgreSQL row.
   */
  public void invalidate(InventoryEntity inventory) {
    redis.delete(stockKey(inventory));
  }

  public void allocate(InventoryEntity inventory, long quantity, AllocationState allocation) {
    requireFlashAllocation(true, allocation);
    List<String> args = commonArgs(inventory, quantity);
    args.add(Long.toString(allocation.version()));
    args.add(Long.toString(allocation.allocatedQuantity()));
    Long result = redis.execute(allocateStockScript, keys(inventory, allocation), args.toArray());
    if (result == null || result == 0L) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Insufficient normal pool for Flash Sale allocation");
    }
    if (result != 1L) throw inconsistent("allocate");
  }

  public void closeCampaign(InventoryEntity inventory, long quantity, AllocationState allocation) {
    requireFlashAllocation(true, allocation);
    List<String> args = commonArgs(inventory, quantity);
    args.add(Long.toString(allocation.version()));
    args.add(Long.toString(allocation.allocatedQuantity()));
    requireSuccess(redis.execute(closeCampaignStockScript, keys(inventory, allocation), args.toArray()), "campaign close");
  }

  private List<String> commonArgs(InventoryEntity inventory, long quantity) {
    return new ArrayList<>(List.of(
      Long.toString(inventory.getVersion()),
      Long.toString(inventory.getOnHandQuantity()),
      Long.toString(inventory.getAllocatedQuantity()),
      Long.toString(inventory.getReservedQuantity()),
      Long.toString(quantity)
    ));
  }

  private List<String> keys(InventoryEntity inventory, AllocationState allocation) {
    return allocation == null
      ? List.of(stockKey(inventory), "")
      : List.of(stockKey(inventory), allocationKey(inventory, allocation.lineId()));
  }

  private String flag(boolean value) {
    return value ? "1" : "0";
  }

  private void requireFlashAllocation(boolean required, AllocationState allocation) {
    if (required && allocation == null) {
      throw new ResponseStatusException(HttpStatus.CONFLICT, "Flash Sale allocation reference is required");
    }
  }

  private void requireSuccess(Long result, String operation) {
    if (result == null || result != 1L) throw inconsistent(operation);
  }

  private ResponseStatusException inconsistent(String operation) {
    return new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Redis inventory state is inconsistent during " + operation
    );
  }

  private String stockKey(InventoryEntity inventory) {
    return STOCK_KEY_PREFIX + inventory.getId() + STOCK_KEY_SUFFIX;
  }

  private String allocationKey(InventoryEntity inventory, UUID lineId) {
    // Same hash tag {inventoryId} as stockKey so both keys can be touched atomically in one Lua script.
    return ALLOCATION_KEY_PREFIX + inventory.getId() + "}:" + lineId + ALLOCATION_KEY_SUFFIX;
  }
}
