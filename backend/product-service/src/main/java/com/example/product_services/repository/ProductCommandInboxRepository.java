package com.example.product_services.repository;

import com.example.product_services.entity.ProductCommandInboxEntity;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface ProductCommandInboxRepository
  extends JpaRepository<ProductCommandInboxEntity, UUID> {

  /** Returns 1 for a freshly recorded command, 0 when the commandId was already processed. */
  @Modifying
  @Query(value = """
    INSERT INTO product_command_inbox (command_id, topic)
    VALUES (:commandId, :topic)
    ON CONFLICT (command_id) DO NOTHING
    """, nativeQuery = true)
  int claim(@Param("commandId") UUID commandId, @Param("topic") String topic);
}
