package com.example.order_service.saga.model;

public enum SagaStepStatus {
  PENDING,
  COMMAND_QUEUED,
  IN_PROGRESS,
  SUCCEEDED,
  FAILED,
  COMPENSATION_PENDING,
  COMPENSATION_QUEUED,
  COMPENSATED,
  COMPENSATION_FAILED
}
