-- Written by the scheduled low-stock job. A product has at most one OPEN alert; when its stock
-- recovers the alert becomes RESOLVED and stays as history.
CREATE TABLE low_stock_alerts (
    id             BIGSERIAL PRIMARY KEY,
    product_id     BIGINT      NOT NULL REFERENCES products (id),
    available_qty  INT         NOT NULL,
    reorder_level  INT         NOT NULL,
    status         VARCHAR(20) NOT NULL DEFAULT 'OPEN' CHECK (status IN ('OPEN', 'RESOLVED')),
    resolved_at    TIMESTAMPTZ,
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);

-- the database itself refuses a second open alert, even if two checks run at the same moment
CREATE UNIQUE INDEX uk_low_stock_open ON low_stock_alerts (product_id) WHERE status = 'OPEN';
