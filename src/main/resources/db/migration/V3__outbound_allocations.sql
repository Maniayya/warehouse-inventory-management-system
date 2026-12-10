-- ============================================================
-- V3: remember WHICH inventory rows an outbound order reserved
-- ============================================================
-- inventory.quantity_reserved is only a total. Pick and cancel must know
-- exactly which rows to reduce or release, so every reservation is stored here.
CREATE TABLE outbound_allocations (
    id                      BIGSERIAL PRIMARY KEY,
    outbound_order_line_id  BIGINT      NOT NULL REFERENCES outbound_order_lines (id) ON DELETE CASCADE,
    inventory_id            BIGINT      NOT NULL REFERENCES inventory (id),
    quantity                INT         NOT NULL CHECK (quantity > 0),
    created_at              TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at              TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_allocations_line ON outbound_allocations (outbound_order_line_id);
CREATE INDEX idx_allocations_inventory ON outbound_allocations (inventory_id);

-- Optimistic locking on the order, like inbound_orders (see V2).
ALTER TABLE outbound_orders ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
