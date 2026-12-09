-- ============================================================
-- V2: inbound receiving support + audit columns on order lines
-- ============================================================

-- Putaway must know where an order's goods were received.
ALTER TABLE inbound_orders ADD COLUMN receiving_location_id BIGINT REFERENCES locations (id);

-- Optimistic locking, so two requests cannot receive the same order twice.
ALTER TABLE inbound_orders ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

-- "All entities have createdAt/updatedAt": the line tables were missing them.
ALTER TABLE inbound_order_lines
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();

ALTER TABLE outbound_order_lines
    ADD COLUMN created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN updated_at TIMESTAMPTZ NOT NULL DEFAULT now();
