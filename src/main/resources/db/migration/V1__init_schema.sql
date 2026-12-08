-- ============================================================
-- V1: Warehouse & Inventory Management System - initial schema
-- Status/type columns are VARCHAR + CHECK so they map to Java
-- enums with @Enumerated(EnumType.STRING).
-- ============================================================

-- ---------- Users ----------
CREATE TABLE users (
    id             BIGSERIAL PRIMARY KEY,
    username       VARCHAR(50)  NOT NULL UNIQUE,
    email          VARCHAR(120) NOT NULL UNIQUE,
    password_hash  VARCHAR(100) NOT NULL,
    role           VARCHAR(20)  NOT NULL CHECK (role IN ('ADMIN', 'MANAGER', 'OPERATOR')),
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- ---------- Master data ----------
CREATE TABLE warehouses (
    id          BIGSERIAL PRIMARY KEY,
    code        VARCHAR(20)  NOT NULL UNIQUE,
    name        VARCHAR(100) NOT NULL,
    address     VARCHAR(255),
    active      BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at  TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at  TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE locations (
    id            BIGSERIAL PRIMARY KEY,
    warehouse_id  BIGINT       NOT NULL REFERENCES warehouses (id),
    code          VARCHAR(30)  NOT NULL,
    type          VARCHAR(20)  NOT NULL CHECK (type IN ('RECEIVING', 'STORAGE', 'PICKING', 'SHIPPING')),
    capacity      INT          CHECK (capacity IS NULL OR capacity > 0),
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    CONSTRAINT uk_location_warehouse_code UNIQUE (warehouse_id, code)
);

CREATE TABLE products (
    id               BIGSERIAL PRIMARY KEY,
    sku              VARCHAR(50)    NOT NULL UNIQUE CHECK (sku = UPPER(sku)),
    name             VARCHAR(150)   NOT NULL,
    description      TEXT,
    category         VARCHAR(60),
    unit_of_measure  VARCHAR(20)    NOT NULL DEFAULT 'EA',
    reorder_level    INT            NOT NULL DEFAULT 0 CHECK (reorder_level >= 0),
    unit_price       NUMERIC(12, 2) NOT NULL DEFAULT 0 CHECK (unit_price >= 0),
    active           BOOLEAN        NOT NULL DEFAULT TRUE,
    created_at       TIMESTAMPTZ    NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ    NOT NULL DEFAULT now()
);
CREATE INDEX idx_products_category ON products (category);

-- ---------- Inventory ----------
CREATE TABLE inventory (
    id                 BIGSERIAL PRIMARY KEY,
    product_id         BIGINT      NOT NULL REFERENCES products (id),
    location_id        BIGINT      NOT NULL REFERENCES locations (id),
    quantity_on_hand   INT         NOT NULL DEFAULT 0 CHECK (quantity_on_hand >= 0),
    quantity_reserved  INT         NOT NULL DEFAULT 0 CHECK (quantity_reserved >= 0),
    version            BIGINT      NOT NULL DEFAULT 0,          -- optimistic locking (@Version)
    created_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT uk_inventory_product_location UNIQUE (product_id, location_id),
    CONSTRAINT ck_inventory_reserved_le_onhand CHECK (quantity_reserved <= quantity_on_hand)
);
CREATE INDEX idx_inventory_location ON inventory (location_id);

-- Append-only audit log of every stock change
CREATE TABLE stock_movements (
    id                BIGSERIAL PRIMARY KEY,
    product_id        BIGINT      NOT NULL REFERENCES products (id),
    from_location_id  BIGINT      REFERENCES locations (id),
    to_location_id    BIGINT      REFERENCES locations (id),
    quantity          INT         NOT NULL CHECK (quantity > 0),
    movement_type     VARCHAR(20) NOT NULL CHECK (movement_type IN
                          ('RECEIPT', 'PUTAWAY', 'PICK', 'SHIPMENT', 'ADJUSTMENT', 'TRANSFER')),
    reference_no      VARCHAR(50),
    performed_by      VARCHAR(50),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CONSTRAINT ck_movement_has_location CHECK (from_location_id IS NOT NULL OR to_location_id IS NOT NULL)
);
CREATE INDEX idx_movements_product_created ON stock_movements (product_id, created_at);
CREATE INDEX idx_movements_type ON stock_movements (movement_type);

-- ---------- Inbound (receiving) ----------
CREATE TABLE inbound_orders (
    id             BIGSERIAL PRIMARY KEY,
    order_no       VARCHAR(30)  NOT NULL UNIQUE,
    warehouse_id   BIGINT       NOT NULL REFERENCES warehouses (id),
    supplier_name  VARCHAR(120) NOT NULL,
    reference_no   VARCHAR(50),
    status         VARCHAR(20)  NOT NULL DEFAULT 'CREATED'
                   CHECK (status IN ('CREATED', 'RECEIVED', 'PUTAWAY_DONE', 'CANCELLED')),
    expected_date  DATE,
    created_by     VARCHAR(50),
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_inbound_status ON inbound_orders (status);

CREATE TABLE inbound_order_lines (
    id                BIGSERIAL PRIMARY KEY,
    inbound_order_id  BIGINT NOT NULL REFERENCES inbound_orders (id) ON DELETE CASCADE,
    product_id        BIGINT NOT NULL REFERENCES products (id),
    expected_qty      INT    NOT NULL CHECK (expected_qty > 0),
    received_qty      INT    NOT NULL DEFAULT 0 CHECK (received_qty >= 0),
    putaway_qty       INT    NOT NULL DEFAULT 0 CHECK (putaway_qty >= 0)
);
CREATE INDEX idx_inbound_lines_order ON inbound_order_lines (inbound_order_id);

-- ---------- Outbound (customer orders) ----------
CREATE TABLE outbound_orders (
    id               BIGSERIAL PRIMARY KEY,
    order_no         VARCHAR(30)  NOT NULL UNIQUE,
    warehouse_id     BIGINT       NOT NULL REFERENCES warehouses (id),
    customer_name    VARCHAR(120) NOT NULL,
    ship_to_address  VARCHAR(255),
    status           VARCHAR(20)  NOT NULL DEFAULT 'CREATED'
                     CHECK (status IN ('CREATED', 'ALLOCATED', 'PICKED', 'SHIPPED', 'CANCELLED')),
    shipped_at       TIMESTAMPTZ,
    created_by       VARCHAR(50),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_outbound_status ON outbound_orders (status);

CREATE TABLE outbound_order_lines (
    id                 BIGSERIAL PRIMARY KEY,
    outbound_order_id  BIGINT NOT NULL REFERENCES outbound_orders (id) ON DELETE CASCADE,
    product_id         BIGINT NOT NULL REFERENCES products (id),
    ordered_qty        INT    NOT NULL CHECK (ordered_qty > 0),
    allocated_qty      INT    NOT NULL DEFAULT 0 CHECK (allocated_qty >= 0),
    picked_qty         INT    NOT NULL DEFAULT 0 CHECK (picked_qty >= 0)
);
CREATE INDEX idx_outbound_lines_order ON outbound_order_lines (outbound_order_id);

-- ---------- Adjustments (approval workflow) ----------
CREATE TABLE stock_adjustments (
    id               BIGSERIAL PRIMARY KEY,
    product_id       BIGINT       NOT NULL REFERENCES products (id),
    location_id      BIGINT       NOT NULL REFERENCES locations (id),
    quantity_change  INT          NOT NULL CHECK (quantity_change <> 0),
    reason           VARCHAR(255) NOT NULL,
    status           VARCHAR(20)  NOT NULL DEFAULT 'PENDING'
                     CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED')),
    requested_by     VARCHAR(50),
    reviewed_by      VARCHAR(50),
    reviewed_at      TIMESTAMPTZ,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_adjustments_status ON stock_adjustments (status);

-- ---------- Bulk upload jobs (async CSV) ----------
CREATE TABLE upload_jobs (
    id             BIGSERIAL PRIMARY KEY,
    file_name      VARCHAR(255) NOT NULL,
    status         VARCHAR(20)  NOT NULL DEFAULT 'PENDING'
                   CHECK (status IN ('PENDING', 'PROCESSING', 'COMPLETED', 'FAILED')),
    total_rows     INT          NOT NULL DEFAULT 0,
    success_rows   INT          NOT NULL DEFAULT 0,
    failed_rows    INT          NOT NULL DEFAULT 0,
    error_details  TEXT,
    created_by     VARCHAR(50),
    started_at     TIMESTAMPTZ,
    completed_at   TIMESTAMPTZ,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);
