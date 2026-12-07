-- 07 §3: 판매·구매 반품. 재고 예약은 계산값이라 테이블·컬럼을 추가하지 않는다 (ADR-19).

-- 반품 누계 카운터 (ADR-20). 처리 전표 불변 규칙의 예외: 반품 처리로만 증가.
ALTER TABLE shipment_lines
    ADD COLUMN returned_quantity INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT shipment_lines_returned_quantity_check CHECK (returned_quantity BETWEEN 0 AND quantity);
ALTER TABLE goods_receipt_lines
    ADD COLUMN returned_quantity INTEGER NOT NULL DEFAULT 0,
    ADD CONSTRAINT goods_receipt_lines_returned_quantity_check CHECK (returned_quantity BETWEEN 0 AND quantity);

ALTER TABLE stock_ledger
    DROP CONSTRAINT stock_ledger_type_check,
    ADD CONSTRAINT stock_ledger_type_check CHECK (type IN ('RECEIPT', 'SHIPMENT', 'TRANSFER_OUT', 'TRANSFER_IN', 'ADJUSTMENT',
                                                          'SALES_RETURN', 'PURCHASE_RETURN')),
    DROP CONSTRAINT stock_ledger_ref_type_check,
    ADD CONSTRAINT stock_ledger_ref_type_check CHECK (ref_type IN ('GOODS_RECEIPT', 'SHIPMENT', 'STOCK_TRANSFER', 'STOCK_ADJUSTMENT',
                                                                  'SALES_RETURN', 'PURCHASE_RETURN'));

ALTER TABLE document_sequences
    DROP CONSTRAINT document_sequences_doc_type_check,
    ADD CONSTRAINT document_sequences_doc_type_check CHECK (doc_type IN ('PO', 'GR', 'SO', 'SH', 'TR', 'AJ', 'SR', 'PR'));

-- 예약 계산(Σ 수량 − 출고수량, CONFIRMED·PARTIAL 수주 라인)용
CREATE INDEX idx_sales_order_lines_item ON sales_order_lines (item_id);

CREATE TABLE sales_returns (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    return_no    VARCHAR(20)  NOT NULL UNIQUE,
    shipment_id  BIGINT       NOT NULL REFERENCES shipments (id),
    warehouse_id BIGINT       NOT NULL REFERENCES warehouses (id),
    return_date  DATE         NOT NULL,
    reason       VARCHAR(500) NOT NULL CHECK (length(trim(reason)) > 0),
    created_by   BIGINT       NOT NULL REFERENCES users (id),
    created_at   TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_sales_returns_shipment ON sales_returns (shipment_id);
CREATE INDEX idx_sales_returns_date ON sales_returns (return_date);

CREATE TABLE sales_return_lines (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    sales_return_id  BIGINT  NOT NULL REFERENCES sales_returns (id),
    shipment_line_id BIGINT  NOT NULL REFERENCES shipment_lines (id),
    item_id          BIGINT  NOT NULL REFERENCES items (id),
    quantity         INTEGER NOT NULL CHECK (quantity > 0),
    UNIQUE (sales_return_id, shipment_line_id)
);

CREATE TABLE purchase_returns (
    id               BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    return_no        VARCHAR(20)  NOT NULL UNIQUE,
    goods_receipt_id BIGINT       NOT NULL REFERENCES goods_receipts (id),
    warehouse_id     BIGINT       NOT NULL REFERENCES warehouses (id),
    return_date      DATE         NOT NULL,
    reason           VARCHAR(500) NOT NULL CHECK (length(trim(reason)) > 0),
    created_by       BIGINT       NOT NULL REFERENCES users (id),
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now()
);
CREATE INDEX idx_purchase_returns_receipt ON purchase_returns (goods_receipt_id);
CREATE INDEX idx_purchase_returns_date ON purchase_returns (return_date);

CREATE TABLE purchase_return_lines (
    id                    BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    purchase_return_id    BIGINT  NOT NULL REFERENCES purchase_returns (id),
    goods_receipt_line_id BIGINT  NOT NULL REFERENCES goods_receipt_lines (id),
    item_id               BIGINT  NOT NULL REFERENCES items (id),
    quantity              INTEGER NOT NULL CHECK (quantity > 0),
    UNIQUE (purchase_return_id, goods_receipt_line_id)
);
