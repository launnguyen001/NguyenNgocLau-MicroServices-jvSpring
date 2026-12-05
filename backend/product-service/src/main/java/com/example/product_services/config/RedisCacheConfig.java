package com.example.product_services.config;

import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.GenericJacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;
import tools.jackson.databind.DefaultTyping;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;

/**
 * Redis-backed Spring Cache for hot catalog reads. DTO records are serialized as JSON so cache
 * entries stay inspectable and schema-tolerant.
 */
@Configuration
@EnableCaching
public class RedisCacheConfig {

  public static final String BRAND_BY_ID = "brandById";
  public static final String CATEGORY_BY_ID = "categoryById";
  public static final String PRODUCT_BY_ID = "productById";

  @Bean
  public RedisCacheManager cacheManager(RedisConnectionFactory connectionFactory) {
    Map<String, RedisCacheConfiguration> configs = new HashMap<>();
    configs.put(BRAND_BY_ID, base().entryTtl(Duration.ofMinutes(30)));
    configs.put(CATEGORY_BY_ID, base().entryTtl(Duration.ofMinutes(30)));
    configs.put(PRODUCT_BY_ID, base().entryTtl(Duration.ofMinutes(10)));

    return RedisCacheManager.builder(connectionFactory)
        .cacheDefaults(base().entryTtl(Duration.ofMinutes(15)))
        .withInitialCacheConfigurations(configs)
        .transactionAware()
        .build();
  }

  private static RedisCacheConfiguration base() {
    JsonMapper mapper =
        JsonMapper.builder()
            .activateDefaultTyping(
                BasicPolymorphicTypeValidator.builder()
                    .allowIfBaseType(Object.class)
                    .build(),
                DefaultTyping.NON_FINAL_AND_RECORDS)
            .build();
    GenericJacksonJsonRedisSerializer serializer =
        new GenericJacksonJsonRedisSerializer(mapper);
    return RedisCacheConfiguration.defaultCacheConfig()
        .disableCachingNullValues()
        .serializeValuesWith(SerializationPair.fromSerializer(serializer));
  }
}
