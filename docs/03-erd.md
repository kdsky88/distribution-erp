# 03. 데이터 모델 (ERD)

DB: PostgreSQL 16, 스키마는 Flyway 마이그레이션(`V1__init.sql`)으로 관리한다.

## 공통 규칙
| 항목 | 규칙 |
|---|---|
| PK | `id BIGINT GENERATED ALWAYS AS IDENTITY` |
| 시각 | `TIMESTAMPTZ`, 날짜만 필요한 업무일자는 `DATE` |
| 금액 | `BIGINT` (원 단위 정수, 소수 없음) |
| 수량 | `INTEGER` (낱개 단위, 소수 수량 없음) |
| 코드값(enum) | `VARCHAR` + `CHECK` 제약 (JPA `@Enumerated(STRING)`) |
| 이름 | 테이블 복수형 snake_case, FK는 `<대상>_id` |
| 삭제 | 기준정보·사용자는 물리 삭제 없음, `active=false`로 비활성화 |
| 생성/수정 | `created_at`, `updated_at`, 업무 문서는 `created_by`(users FK) |

## 1. 전체 ERD

```mermaid
erDiagram
    users ||--o{ purchase_orders : "작성"
    users ||--o{ audit_logs : "행위자"

    partners ||--o{ purchase_orders : "공급사"
    partners ||--o{ sales_orders : "고객"

    items ||--o{ stocks : ""
    warehouses ||--o{ stocks : ""
    items ||--o{ stock_ledger : ""
    warehouses ||--o{ stock_ledger : ""

    purchase_orders ||--|{ purchase_order_lines : ""
    purchase_orders ||--o{ goods_receipts : "부분입고"
    goods_receipts ||--|{ goods_receipt_lines : ""
    purchase_order_lines ||--o{ goods_receipt_lines : ""
    warehouses ||--o{ goods_receipts : "입고창고"

    sales_orders ||--|{ sales_order_lines : ""
    sales_orders ||--o{ shipments : "부분출고"
    shipments ||--|{ shipment_lines : ""
    sales_order_lines ||--o{ shipment_lines : ""
    warehouses ||--o{ shipments : "출고창고"

    stock_transfers ||--|{ stock_transfer_lines : ""
    warehouses ||--o{ stock_transfers : "출발/도착"
    stock_adjustments ||--|{ stock_adjustment_lines : ""
    warehouses ||--o{ stock_adjustments : ""

    items ||--o{ purchase_order_lines : ""
    items ||--o{ sales_order_lines : ""
```

> 가독성을 위해 `created_by → users` 관계는 발주 하나만 표시. 모든 업무 문서(발주·수주·입고·출고·이동·조정)와 수불 이력이 같은 관계를 가진다.

## 2. 도메인별 상세

### 2.1 사용자 / 감사

```mermaid
erDiagram
    users {
        bigint id PK
        varchar username UK "로그인 ID"
        varchar password_hash "BCrypt"
        varchar name
        varchar role "ADMIN|PURCHASE|SALES|WAREHOUSE"
        boolean active
        timestamptz created_at
        timestamptz updated_at
    }
    audit_logs {
        bigint id PK
        bigint user_id FK "nullable (로그인 실패)"
        varchar username "당시 입력값 보존"
        varchar action "CREATE|UPDATE|CONFIRM|..."
        varchar target_type "PURCHASE_ORDER 등"
        bigint target_id "nullable"
        jsonb detail "변경 전/후 요약"
        timestamptz created_at
    }
    users ||--o{ audit_logs : ""
```

- 사용자 1명 = 역할 1개 (다중 역할 불필요, 01 권한 매트릭스 기준).
- `audit_logs`는 append-only. 인덱스: `(target_type, target_id)`, `(user_id, created_at)`, `(created_at)`.

### 2.2 기준정보

```mermaid
erDiagram
    items {
        bigint id PK
        varchar code UK
        varchar name
        varchar unit "EA, BOX 등"
        bigint purchase_price "표준 매입가"
        bigint sales_price "표준 판매가"
        int safety_stock "전 창고 합계 기준"
        boolean active
    }
    partners {
        bigint id PK
        varchar name
        varchar type "SUPPLIER|CUSTOMER|BOTH"
        varchar business_no UK "사업자번호"
        varchar contact_name
        varchar phone
        varchar email
        boolean active
    }
    warehouses {
        bigint id PK
        varchar code UK
        varchar name
        varchar address
        boolean active
    }
```

- 안전재고는 품목 단위(전 창고 합계와 비교). 창고별 안전재고는 범위 밖.
- 발주의 공급사는 `type IN (SUPPLIER, BOTH)`, 수주의 고객은 `type IN (CUSTOMER, BOTH)` — 애플리케이션에서 검증.
- 비활성 기준정보는 신규 문서에서 선택 불가, 기존 문서 조회는 정상.

### 2.3 재고

```mermaid
erDiagram
    stocks {
        bigint id PK
        bigint item_id FK
        bigint warehouse_id FK
        int quantity "CHECK >= 0"
        timestamptz updated_at
    }
    stock_ledger {
        bigint id PK
        bigint item_id FK
        bigint warehouse_id FK
        varchar type "RECEIPT|SHIPMENT|TRANSFER_OUT|TRANSFER_IN|ADJUSTMENT"
        int quantity_change "부호 있음"
        int balance_after "변동 후 재고"
        varchar ref_type "GOODS_RECEIPT 등"
        bigint ref_id "원천 전표 ID"
        bigint created_by FK
        timestamptz created_at
    }
    items ||--o{ stocks : ""
    warehouses ||--o{ stocks : ""
    items ||--o{ stock_ledger : ""
    warehouses ||--o{ stock_ledger : ""
```

- `stocks`: `UNIQUE(item_id, warehouse_id)`. 행이 없으면 재고 0. 첫 입고/이동 시 생성.
- `stocks.quantity CHECK (quantity >= 0)` — 애플리케이션 검증이 뚫려도 DB가 음수 재고를 막는 최후 방어선.
- `stock_ledger`: append-only. `ref_type/ref_id`는 여러 전표 테이블을 가리키는 다형 참조라 FK 없음(의도적).
  인덱스: `(item_id, warehouse_id, created_at)`, `(ref_type, ref_id)`.
- `balance_after`로 이력 화면에서 "그 시점 재고"를 바로 보여준다.

### 2.4 구매

```mermaid
erDiagram
    purchase_orders {
        bigint id PK
        varchar order_no UK "PO-yyyyMMdd-####"
        bigint supplier_id FK "partners"
        date order_date
        date due_date
        varchar status "DRAFT|CONFIRMED|PARTIAL|COMPLETED|CLOSED|CANCELLED"
        bigint total_amount "라인 합계 (비정규화)"
        varchar memo
        bigint created_by FK
        bigint version "낙관적 락"
    }
    purchase_order_lines {
        bigint id PK
        bigint purchase_order_id FK
        int line_no
        bigint item_id FK
        int quantity "CHECK > 0"
        bigint unit_price "CHECK >= 0"
        bigint amount "quantity * unit_price"
        int received_quantity "CHECK 0..quantity"
    }
    goods_receipts {
        bigint id PK
        varchar receipt_no UK "GR-yyyyMMdd-####"
        bigint purchase_order_id FK
        bigint warehouse_id FK
        date receipt_date
        bigint created_by FK
    }
    goods_receipt_lines {
        bigint id PK
        bigint goods_receipt_id FK
        bigint purchase_order_line_id FK
        bigint item_id FK
        int quantity "CHECK > 0"
    }
    purchase_orders ||--|{ purchase_order_lines : ""
    purchase_orders ||--o{ goods_receipts : ""
    goods_receipts ||--|{ goods_receipt_lines : ""
    purchase_order_lines ||--o{ goods_receipt_lines : ""
```

- `purchase_order_lines`: `UNIQUE(purchase_order_id, item_id)` — 한 발주에 같은 품목 중복 라인 금지(수량 합쳐서 입력).
- `CHECK (received_quantity BETWEEN 0 AND quantity)` — 과입고를 DB에서도 차단.
- `total_amount`는 DRAFT 저장 시마다 재계산. 목록 화면에서 합계 집계 쿼리를 피하려는 비정규화.
- `version`: DRAFT 상태에서 두 사람이 동시에 수정하면 늦은 쪽이 409.

### 2.5 판매
구매와 대칭 구조.

| 구매 | 판매 |
|---|---|
| `purchase_orders` (supplier_id) | `sales_orders` (customer_id), 번호 `SO-` |
| `purchase_order_lines` (received_quantity) | `sales_order_lines` (shipped_quantity) |
| `goods_receipts` (`GR-`) | `shipments` (`SH-`, shipment_date) |
| `goods_receipt_lines` | `shipment_lines` (sales_order_line_id) |

제약·인덱스도 동일하게 적용.

### 2.6 창고 이동 / 재고 조정

```mermaid
erDiagram
    stock_transfers {
        bigint id PK
        varchar transfer_no UK "TR-yyyyMMdd-####"
        bigint from_warehouse_id FK
        bigint to_warehouse_id FK "CHECK from <> to"
        date transfer_date
        varchar memo
        bigint created_by FK
    }
    stock_transfer_lines {
        bigint id PK
        bigint stock_transfer_id FK
        bigint item_id FK
        int quantity "CHECK > 0"
    }
    stock_adjustments {
        bigint id PK
        varchar adjustment_no UK "AJ-yyyyMMdd-####"
        bigint warehouse_id FK
        varchar reason "필수"
        bigint created_by FK
    }
    stock_adjustment_lines {
        bigint id PK
        bigint stock_adjustment_id FK
        bigint item_id FK
        int system_quantity "조정 전 재고"
        int counted_quantity "실사 수량 CHECK >= 0"
        int difference "counted - system, CHECK <> 0"
    }
    stock_transfers ||--|{ stock_transfer_lines : ""
    stock_adjustments ||--|{ stock_adjustment_lines : ""
```

- 이동·조정 라인 모두 `UNIQUE(문서_id, item_id)`.
- 조정 한 건 = 한 창고의 여러 품목 실사 결과.

### 2.7 문서 번호 채번

```mermaid
erDiagram
    document_sequences {
        varchar doc_type PK "PO|GR|SO|SH|TR|AJ"
        date seq_date PK
        int last_seq
    }
```

채번은 한 문장으로 원자적으로 처리해 동시 요청에도 번호가 겹치지 않는다:

```sql
INSERT INTO document_sequences (doc_type, seq_date, last_seq) VALUES (:type, :date, 1)
ON CONFLICT (doc_type, seq_date) DO UPDATE SET last_seq = document_sequences.last_seq + 1
RETURNING last_seq;
```

`COUNT(*)+1` 방식은 동시 요청 시 중복 번호가 나므로 쓰지 않는다. 문서 번호 컬럼의 `UNIQUE`가 2차 방어선.

## 3. 테이블 목록 요약
| 도메인 | 테이블 | 비고 |
|---|---|---|
| 시스템 | users, audit_logs | |
| 기준정보 | items, partners, warehouses | 비활성화만 |
| 재고 | stocks, stock_ledger | 재고는 이력의 캐시, 불변식으로 검증 |
| 구매 | purchase_orders, purchase_order_lines, goods_receipts, goods_receipt_lines | |
| 판매 | sales_orders, sales_order_lines, shipments, shipment_lines | |
| 재고 문서 | stock_transfers, stock_transfer_lines, stock_adjustments, stock_adjustment_lines | |
| 공통 | document_sequences | 채번 |

총 19개 테이블.

## 4. 02-process 불변식과의 대응
| 불변식 | 보장 수단 |
|---|---|
| 현재 재고 = Σ 이력 | 재고 변경은 하나의 서비스 메서드만 통과(재고+이력 동시 기록), 통합 테스트로 검증 |
| 재고 ≥ 0 | 행 잠금 후 검증 + `CHECK (quantity >= 0)` |
| 0 ≤ 처리완료 ≤ 주문수량 | 서비스 검증 + `CHECK (received/shipped_quantity BETWEEN 0 AND quantity)` |
| 문서 번호 유일 | `document_sequences` 원자적 채번 + `UNIQUE` |
