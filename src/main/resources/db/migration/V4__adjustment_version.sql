-- Optimistic locking for adjustments: two managers approving the same request at the
-- same moment must not both apply it to stock.
ALTER TABLE stock_adjustments ADD COLUMN version BIGINT NOT NULL DEFAULT 0;
