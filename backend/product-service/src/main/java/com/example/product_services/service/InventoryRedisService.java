package com.example.product_services.service;

import com.example.product_services.entity.InventoryEntity;
import java.util.List;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

@Service
public class InventoryRedisService {

  private static final String STOCK_KEY_PREFIX = "product:inventory:{";
  private static final String STOCK_KEY_SUFFIX = "}:stock";

  private final StringRedisTemplate redis;
  private final RedisScript<Long> reserveStockScript;
  private final RedisScript<Long> releaseStockScript;
  private final RedisScript<Long> confirmStockScript;
  private final RedisScript<Long> restockCommittedScript;

  public InventoryRedisService(
    StringRedisTemplate redis,
    @Qualifier("reserveStockScript") RedisScript<Long> reserveStockScript,
    @Qualifier("releaseStockScript") RedisScript<Long> releaseStockScript,
    @Qualifier("confirmStockScript") RedisScript<Long> confirmStockScript,
    @Qualifier("restockCommittedScript") RedisScript<Long> restockCommittedScript
  ) {
    this.redis = redis;
    this.reserveStockScript = reserveStockScript;
    this.releaseStockScript = releaseStockScript;
    this.confirmStockScript = confirmStockScript;
    this.restockCommittedScript = restockCommittedScript;
  }

  public void reserve(InventoryEntity inventory, long quantity) {
    Long result = execute(reserveStockScript, inventory, quantity);
    if (result == null || result == 0L) {
      throw new ResponseStatusException(
        HttpStatus.CONFLICT,
        "Insufficient available stock"
      );
    }
    if (result != 1L) {
      throw inconsistent("reserve");
    }
  }

  public void release(InventoryEntity inventory, long quantity) {
    requireSuccess(execute(releaseStockScript, inventory, quantity), "release");
  }

  public void confirm(InventoryEntity inventory, long quantity) {
    requireSuccess(execute(confirmStockScript, inventory, quantity), "confirm");
  }

  public void restockCommitted(InventoryEntity inventory, long quantity) {
    requireSuccess(execute(restockCommittedScript, inventory, quantity), "committed restock");
  }

  private Long execute(
    RedisScript<Long> script,
    InventoryEntity inventory,
    long quantity
  ) {
    return redis.execute(
      script,
      List.of(stockKey(inventory)),
      Long.toString(inventory.getVersion()),
      Long.toString(inventory.getOnHandQuantity()),
      Long.toString(inventory.getReservedQuantity()),
      Long.toString(quantity)
    );
  }

  private void requireSuccess(Long result, String operation) {
    if (result == null || result != 1L) {
      throw inconsistent(operation);
    }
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
}
