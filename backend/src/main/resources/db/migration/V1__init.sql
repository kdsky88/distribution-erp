-- 03-erd 전체 DDL. 이후 변경은 V2__ 이후 파일로만.

CREATE TABLE users (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username      VARCHAR(50)  NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    name          VARCHAR(100) NOT NULL,
    role          VARCHAR(20)  NOT NULL CHECK (role IN ('ADMIN', 'PURCHASE', 'SALES', 'WAREHOUSE')),
    active        BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE audit_logs (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    user_id     BIGINT REFERENCES users (id),
    username    VARCHAR(50) NOT NULL,
    action      VARCHAR(20) NOT NULL CHECK (action IN ('CREATE', 'UPDATE', 'DEACTIVATE', 'CONFIRM', 'CANCEL', 'CLOSE',
                                                       'LOGIN_SUCCESS', 'LOGIN_FAILURE')),
    target_type VARCHAR(30) NOT NULL,
    target_id   BIGINT,
    detail      JSONB,
    created_at  TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_audit_logs_target ON audit_logs (target_type, target_id);
CREATE INDEX idx_audit_logs_user_created ON audit_logs (user_id, created_at);
CREATE INDEX idx_audit_logs_created ON audit_logs (created_at);

-- 기준정보
CREATE TABLE items (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code           VARCHAR(30)  NOT NULL UNIQUE,
    name           VARCHAR(100) NOT NULL,
    unit           VARCHAR(20)  NOT NULL,
    purchase_price BIGINT       NOT NULL CHECK (purchase_price >= 0),
    sales_price    BIGINT       NOT NULL CHECK (sales_price >= 0),
    safety_stock   INTEGER      NOT NULL CHECK (safety_stock >= 0),
    active         BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at     TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE partners (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name         VARCHAR(100) NOT NULL,
    type         VARCHAR(20)  NOT NULL CHECK (type IN ('SUPPLIER', 'CUSTOMER', 'BOTH')),
    business_no  VARCHAR(20)  NOT NULL UNIQUE,
    contact_name VARCHAR(50),
    phone        VARCHAR(30),
    email        VARCHAR(100),
    active       BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE warehouses (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    code       VARCHAR(30)  NOT NULL UNIQUE,
    name       VARCHAR(100) NOT NULL,
    address    VARCHAR(200),
    active     BOOLEAN      NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- 재고
CREATE TABLE stocks (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_id      BIGINT      NOT NULL REFERENCES items (id),
    warehouse_id BIGINT      NOT NULL REFERENCES warehouses (id),
    quantity     INTEGER     NOT NULL DEFAULT 0 CHECK (quantity >= 0),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (item_id, warehouse_id)
);

CREATE TABLE stock_ledger (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    item_id         BIGINT      NOT NULL REFERENCES items (id),
    warehouse_id    BIGINT      NOT NULL REFERENCES warehouses (id),
    type            VARCHAR(20) NOT NULL CHECK (type IN ('RECEIPT', 'SHIPMENT', 'TRANSFER_OUT', 'TRANSFER_IN', 'ADJUSTMENT')),
    quantity_change INTEGER     NOT NULL CHECK (quantity_change <> 0),
    balance_after   INTEGER     NOT NULL CHECK (balance_after >= 0),
    ref_type        VARCHAR(30) NOT NULL CHECK (ref_type IN ('GOODS_RECEIPT', 'SHIPMENT', 'STOCK_TRANSFER', 'STOCK_ADJUSTMENT')),
    ref_id          BIGINT      NOT NULL, -- 다형 참조라 FK 없음 (의도적)
    created_by      BIGINT      NOT NULL REFERENCES users (id),
    created_at      TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_stock_ledger_item_wh_created ON stock_ledger (item_id, warehouse_id, created_at);
CREATE INDEX idx_stock_ledger_ref ON stock_ledger (ref_type, ref_id);

-- 구매
CREATE TABLE purchase_orders (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_no     VARCHAR(20) NOT NULL UNIQUE,
    supplier_id  BIGINT      NOT NULL REFERENCES partners (id),
    order_date   DATE        NOT NULL,
    due_date     DATE,
    status       VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'CONFIRMED', 'PARTIAL', 'COMPLETED', 'CLOSED', 'CANCELLED')),
    total_amount BIGINT      NOT NULL DEFAULT 0 CHECK (total_amount >= 0),
    memo         VARCHAR(500),
    created_by   BIGINT      NOT NULL REFERENCES users (id),
    version      BIGINT      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_purchase_orders_supplier ON purchase_orders (supplier_id);
CREATE INDEX idx_purchase_orders_status_date ON purchase_orders (status, order_date);

CREATE TABLE purchase_order_lines (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    purchase_order_id BIGINT  NOT NULL REFERENCES purchase_orders (id),
    line_no           INTEGER NOT NULL,
    item_id           BIGINT  NOT NULL REFERENCES items (id),
    quantity          INTEGER NOT NULL CHECK (quantity > 0),
    unit_price        BIGINT  NOT NULL CHECK (unit_price >= 0),
    amount            BIGINT  NOT NULL CHECK (amount >= 0),
    received_quantity INTEGER NOT NULL DEFAULT 0,
    CHECK (received_quantity BETWEEN 0 AND quantity),
    UNIQUE (purchase_order_id, item_id)
);

CREATE TABLE goods_receipts (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    receipt_no        VARCHAR(20) NOT NULL UNIQUE,
    purchase_order_id BIGINT      NOT NULL REFERENCES purchase_orders (id),
    warehouse_id      BIGINT      NOT NULL REFERENCES warehouses (id),
    receipt_date      DATE        NOT NULL,
    created_by        BIGINT      NOT NULL REFERENCES users (id),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_goods_receipts_po ON goods_receipts (purchase_order_id);
CREATE INDEX idx_goods_receipts_date ON goods_receipts (receipt_date);

CREATE TABLE goods_receipt_lines (
    id                     BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    goods_receipt_id       BIGINT  NOT NULL REFERENCES goods_receipts (id),
    purchase_order_line_id BIGINT  NOT NULL REFERENCES purchase_order_lines (id),
    item_id                BIGINT  NOT NULL REFERENCES items (id),
    quantity               INTEGER NOT NULL CHECK (quantity > 0),
    UNIQUE (goods_receipt_id, purchase_order_line_id)
);

-- 판매 (구매와 대칭)
CREATE TABLE sales_orders (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    order_no     VARCHAR(20) NOT NULL UNIQUE,
    customer_id  BIGINT      NOT NULL REFERENCES partners (id),
    order_date   DATE        NOT NULL,
    due_date     DATE,
    status       VARCHAR(20) NOT NULL CHECK (status IN ('DRAFT', 'CONFIRMED', 'PARTIAL', 'COMPLETED', 'CLOSED', 'CANCELLED')),
    total_amount BIGINT      NOT NULL DEFAULT 0 CHECK (total_amount >= 0),
    memo         VARCHAR(500),
    created_by   BIGINT      NOT NULL REFERENCES users (id),
    version      BIGINT      NOT NULL DEFAULT 0,
    created_at   TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at   TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_sales_orders_customer ON sales_orders (customer_id);
CREATE INDEX idx_sales_orders_status_date ON sales_orders (status, order_date);

CREATE TABLE sales_order_lines (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sales_order_id   BIGINT  NOT NULL REFERENCES sales_orders (id),
    line_no          INTEGER NOT NULL,
    item_id          BIGINT  NOT NULL REFERENCES items (id),
    quantity         INTEGER NOT NULL CHECK (quantity > 0),
    unit_price       BIGINT  NOT NULL CHECK (unit_price >= 0),
    amount           BIGINT  NOT NULL CHECK (amount >= 0),
    shipped_quantity INTEGER NOT NULL DEFAULT 0,
    CHECK (shipped_quantity BETWEEN 0 AND quantity),
    UNIQUE (sales_order_id, item_id)
);

CREATE TABLE shipments (
    id             BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shipment_no    VARCHAR(20) NOT NULL UNIQUE,
    sales_order_id BIGINT      NOT NULL REFERENCES sales_orders (id),
    warehouse_id   BIGINT      NOT NULL REFERENCES warehouses (id),
    shipment_date  DATE        NOT NULL,
    created_by     BIGINT      NOT NULL REFERENCES users (id),
    created_at     TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at     TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX idx_shipments_so ON shipments (sales_order_id);
CREATE INDEX idx_shipments_date ON shipments (shipment_date);

CREATE TABLE shipment_lines (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    shipment_id         BIGINT  NOT NULL REFERENCES shipments (id),
    sales_order_line_id BIGINT  NOT NULL REFERENCES sales_order_lines (id),
    item_id             BIGINT  NOT NULL REFERENCES items (id),
    quantity            INTEGER NOT NULL CHECK (quantity > 0),
    UNIQUE (shipment_id, sales_order_line_id)
);

-- 창고 이동 / 재고 조정
CREATE TABLE stock_transfers (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    transfer_no       VARCHAR(20) NOT NULL UNIQUE,
    from_warehouse_id BIGINT      NOT NULL REFERENCES warehouses (id),
    to_warehouse_id   BIGINT      NOT NULL REFERENCES warehouses (id),
    transfer_date     DATE        NOT NULL,
    memo              VARCHAR(500),
    created_by        BIGINT      NOT NULL REFERENCES users (id),
    created_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at        TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (from_warehouse_id <> to_warehouse_id)
);

CREATE TABLE stock_transfer_lines (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    stock_transfer_id BIGINT  NOT NULL REFERENCES stock_transfers (id),
    item_id           BIGINT  NOT NULL REFERENCES items (id),
    quantity          INTEGER NOT NULL CHECK (quantity > 0),
    UNIQUE (stock_transfer_id, item_id)
);

CREATE TABLE stock_adjustments (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    adjustment_no VARCHAR(20)  NOT NULL UNIQUE,
    warehouse_id  BIGINT       NOT NULL REFERENCES warehouses (id),
    reason        VARCHAR(500) NOT NULL CHECK (length(trim(reason)) > 0),
    created_by    BIGINT       NOT NULL REFERENCES users (id),
    created_at    TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at    TIMESTAMPTZ  NOT NULL DEFAULT now()
);

CREATE TABLE stock_adjustment_lines (
    id                  BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    stock_adjustment_id BIGINT  NOT NULL REFERENCES stock_adjustments (id),
    item_id             BIGINT  NOT NULL REFERENCES items (id),
    system_quantity     INTEGER NOT NULL CHECK (system_quantity >= 0),
    counted_quantity    INTEGER NOT NULL CHECK (counted_quantity >= 0),
    difference          INTEGER NOT NULL CHECK (difference <> 0),
    CHECK (difference = counted_quantity - system_quantity),
    UNIQUE (stock_adjustment_id, item_id)
);

-- 문서 채번 (ADR-07)
CREATE TABLE document_sequences (
    doc_type VARCHAR(2) NOT NULL CHECK (doc_type IN ('PO', 'GR', 'SO', 'SH', 'TR', 'AJ')),
    seq_date DATE       NOT NULL,
    last_seq INTEGER    NOT NULL,
    PRIMARY KEY (doc_type, seq_date)
);
