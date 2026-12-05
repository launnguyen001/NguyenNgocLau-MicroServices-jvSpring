package com.example.product_services.service;

import com.example.product_services.entity.InventoryEntity;
import java.util.List;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Service;

@Service
public class InventoryRedisService {
  private static final String STOCK_KEY_PREFIX = "product:inventory:{";
  private static final String STOCK_KEY_SUFFIX = "}:stock";

  private final StringRedisTemplate redis;
  private final RedisScript<Long> reserveStockScript;
  private final RedisScript<Long> releaseStockScript;
  private final RedisScript<Long> confirmStockScript;

  public InventoryRedisService(
      StringRedisTemplate redis,
      RedisScript<Long> reserveStockScript,
      RedisScript<Long> releaseStockScript,
      RedisScript<Long> confirmStockScript) {
    this.redis = redis;
    this.reserveStockScript = reserveStockScript;
    this.releaseStockScript = releaseStockScript;
    this.confirmStockScript = confirmStockScript;
  }

  public void reserve(InventoryEntity inventory, long quantity) {
    Long result = execute(reserveStockScript, inventory, quantity);
    if (result == null || result == 0L) {
      throw new IllegalStateException("Redis stock reservation returned no result or insufficient stock");
    }
    if (result != 1L) {
      throw new IllegalStateException("Redis stock reservation detected inconsistent inventory state");
    }
  }

  public void release(InventoryEntity inventory, long quantity) {
    requireSuccess(execute(releaseStockScript, inventory, quantity), "release");
  }

  public void confirm(InventoryEntity inventory, long quantity) {
    requireSuccess(execute(confirmStockScript, inventory, quantity), "confirm");
  }

  private Long execute(RedisScript<Long> script, InventoryEntity inventory, long quantity) {
    return redis.execute(
        script,
        List.of(stockKey(inventory)),
        Long.toString(inventory.getVersion()),
        Long.toString(inventory.getOnHandQuantity()),
        Long.toString(inventory.getReservedQuantity()),
        Long.toString(quantity));
  }

  private void requireSuccess(Long result, String operation) {
    if (result == null || result != 1L) {
      throw new IllegalStateException("Redis stock " + operation + " failed: inconsistent inventory state");
    }
  }

  private String stockKey(InventoryEntity inventory) {
    return STOCK_KEY_PREFIX + inventory.getId() + STOCK_KEY_SUFFIX;
  }
}
