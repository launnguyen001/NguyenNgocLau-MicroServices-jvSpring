package com.example.order_service.saga.model;

public enum SagaStatus {
  STARTED,
  RUNNING,
  COMPENSATING,
  COMPLETED,
  FAILED,
  CANCEL_REQUESTED,
  COMPENSATION_FAILED,
  MANUAL_REVIEW;

  public boolean isTerminal() {
    return this == COMPLETED || this == FAILED;
  }
}
