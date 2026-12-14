package com.example.shipping_service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest(properties = "spring.kafka.listener.auto-startup=false")
class ShippingMigrationSmokeTest {
  @Autowired JdbcTemplate jdbc;

  @Test
  void shipmentsTableContainsCustomerReferenceForNotificationRouting() {
    Integer count=jdbc.queryForObject("""
      SELECT COUNT(*) FROM information_schema.columns
      WHERE table_schema=current_schema() AND table_name='shipments' AND column_name='customer_id'
      """,Integer.class);
    assertEquals(1,count);
  }
}
