ALTER TABLE shipments
    ADD COLUMN customer_opted_out BOOLEAN NOT NULL DEFAULT FALSE;

-- A shipment can have only one active conversation at a time.
CREATE UNIQUE INDEX uq_conversations_one_active_per_shipment
    ON conversations (shipment_id)
    WHERE status = 'ACTIVE';