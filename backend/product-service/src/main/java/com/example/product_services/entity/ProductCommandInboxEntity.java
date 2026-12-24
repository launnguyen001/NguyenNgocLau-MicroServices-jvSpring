package com.example.product_services.entity;

import jakarta.persistence.*;
import java.time.Instant;
import java.util.UUID;

/** Kafka command inbox deduplicated atomically with the inventory transaction. */
@Entity
@Table(name = "product_command_inbox")
public class ProductCommandInboxEntity {

  @Id
  @Column(name = "command_id", nullable = false)
  private UUID commandId;

  @Column(name = "topic", nullable = false, length = 120)
  private String topic;

  @Column(name = "received_at", nullable = false)
  private Instant receivedAt;

  public ProductCommandInboxEntity() {}

  public ProductCommandInboxEntity(UUID commandId, String topic) {
    this.commandId = commandId;
    this.topic = topic;
    this.receivedAt = Instant.now();
  }

  public UUID getCommandId() { return commandId; }
  public String getTopic() { return topic; }
  public Instant getReceivedAt() { return receivedAt; }
}
