package com.example.product_services.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.io.ClassPathResource;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;

@Configuration
public class InventoryLuaConfig {

  private RedisScript<Long> script(String path) {
    DefaultRedisScript<Long> script = new DefaultRedisScript<>();
    script.setLocation(new ClassPathResource(path));
    script.setResultType(Long.class);
    return script;
  }

  @Bean
  public RedisScript<Long> reserveStockScript() {
    return script("redis/lua/reserve_stock.lua");
  }

  @Bean
  public RedisScript<Long> releaseStockScript() {
    return script("redis/lua/release_stock.lua");
  }

  @Bean
  public RedisScript<Long> confirmStockScript() {
    return script("redis/lua/confirm_stock.lua");
  }

  @Bean
  public RedisScript<Long> restockCommittedScript() {
    return script("redis/lua/restock_committed.lua");
  }

  @Bean
  public RedisScript<Long> allocateStockScript() {
    return script("redis/lua/flash_sale/allocate_stock.lua");
  }

  @Bean
  public RedisScript<Long> closeCampaignStockScript() {
    return script("redis/lua/flash_sale/close_campaign_stock.lua");
  }
}
