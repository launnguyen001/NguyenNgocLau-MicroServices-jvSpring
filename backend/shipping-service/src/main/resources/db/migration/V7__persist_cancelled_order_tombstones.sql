CREATE TABLE shipment_order_cancellations (
  order_id UUID PRIMARY KEY,
  customer_id UUID NOT NULL,
  cancelled_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
