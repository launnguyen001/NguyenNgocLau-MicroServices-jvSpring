-- Normalize shipment states left behind by the former GHN order-creation workflow.
-- CREATE_PENDING was created when an order first entered seller confirmation.
-- READY_FOR_CARRIER meant the seller had prepared the parcel and it was awaiting handover.
UPDATE shipments
SET shipment_status = 'AWAITING_SELLER',
    updated_at = now()
WHERE shipment_status = 'CREATE_PENDING';

UPDATE shipments
SET shipment_status = 'READY_FOR_HANDOVER',
    updated_at = now()
WHERE shipment_status = 'READY_FOR_CARRIER';
