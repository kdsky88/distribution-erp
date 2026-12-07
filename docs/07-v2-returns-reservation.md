# 07. v2 확장 설계 — 반품 · 재고 예약 · E2E 테스트

v1(01~06) 위에 추가되는 변경만 정리한다. 여기 적히지 않은 규칙은 01~06을 그대로 따른다.
**API 계약은 04 + 이 문서 §5가 함께 기준**이다.

## 1. 요구사항

### 1.1 반품 (RT)
- RT-01 **판매 반품**: 고객이 돌려준 상품을 창고로 받는다. 원래 **출고 전표**를 기준으로 하고, 출고 라인별로 `출고수량 − 기반품수량`까지만 반품할 수 있다. 재고 +.
- RT-02 **구매 반품**: 공급사에 상품을 돌려보낸다. 원래 **입고 전표**를 기준으로 하고, 입고 라인별로 `입고수량 − 기반품수량`까지만. 재고 −, 창고 재고·가용재고가 부족하면 거부.
- RT-03 반품 창고는 원 전표의 창고가 기본값이고, 다른 활성 창고로 바꿀 수 있다.
- RT-04 반품 사유 필수. 반품 전표는 생성 후 수정·삭제 불가 (처리 전표 규칙 동일).
- RT-05 반품은 **주문서 상태와 처리완료수량을 바꾸지 않는다**. 납품이 끝난 뒤의 별도 거래로 보고, 재납품이 필요하면 새 수주를 만든다.
- RT-06 대시보드 월별 매출·매입은 반품을 뺀 **순액**으로 표시한다.

### 1.2 재고 예약 (RS)
- RS-01 `예약수량(품목) = Σ (수량 − 출고수량)`, 대상은 상태가 CONFIRMED·PARTIAL인 수주의 라인.
- RS-02 `가용재고(품목) = 전 창고 재고 합계 − 예약수량`.
- RS-03 **수주 확정 시** 라인마다 `수량 ≤ 가용재고`가 아니면 확정 거부 (400 `INSUFFICIENT_STOCK`, 어떤 품목이 얼마나 부족한지 메시지에 포함).
- RS-04 예약 해제는 따로 하지 않는다. 출고하면 잔량이 줄고, 취소·마감하면 대상 상태에서 빠지므로 **계산 결과가 자동으로 바뀐다**.
- RS-05 구매 반품은 가용재고를 넘어 재고를 뺄 수 없다 (예약된 재고를 공급사에 돌려보내지 못하게).
- RS-06 재고 조정은 실물을 반영하는 것이므로 가용재고와 관계없이 허용한다. 그 결과 가용재고가 음수가 될 수 있고, 화면에 빨간색으로 표시한다(부족 상태).
- RS-07 안전재고 미달 판단은 v1과 같이 **전체 재고** 기준 (안전재고는 물리 재고 개념).

### 1.3 권한
| 기능 | ADMIN | PURCHASE | SALES | WAREHOUSE |
|---|---|---|---|---|
| 판매 반품 등록 | X | - | R | X |
| 구매 반품 등록 | X | R | - | X |
| 반품 조회 | R | R | R | R |

(반품은 실물이 움직이므로 창고 담당이 처리한다.)

## 2. 업무 프로세스

### 2.1 판매 반품
```mermaid
sequenceDiagram
    actor W as 창고담당
    participant API as 판매반품 API
    participant DB as DB (단일 트랜잭션)
    W->>API: 반품 요청 (출고전표ID, 창고, 사유, 라인별 수량)
    API->>DB: 출고 전표 행 잠금
    alt 반품수량 > 출고수량 − 기반품 또는 ≤ 0
        API-->>W: 400 VALIDATION_ERROR
    else
        API->>DB: 판매반품 전표 + 라인 생성
        API->>DB: 재고 += 수량 (StockService, 이력 SALES_RETURN)
        API->>DB: 출고 라인 반품수량 += 수량
        API->>DB: 감사 로그
        API-->>W: 201
    end
```

### 2.2 구매 반품
```mermaid
sequenceDiagram
    actor W as 창고담당
    participant API as 구매반품 API
    participant DB as DB (단일 트랜잭션)
    W->>API: 반품 요청 (입고전표ID, 창고, 사유, 라인별 수량)
    API->>DB: 입고 전표 행 잠금
    API->>DB: 품목 행 잠금 (품목ID 순)
    API->>DB: 재고 행 잠금 (품목ID, 창고ID 순)
    alt 수량 검증 실패
        API-->>W: 400 VALIDATION_ERROR
    else 창고 재고 < 수량 또는 가용재고 < 수량
        API-->>W: 400 INSUFFICIENT_STOCK
    else
        API->>DB: 구매반품 전표 + 라인, 재고 −= 수량 (이력 PURCHASE_RETURN)
        API->>DB: 입고 라인 반품수량 += 수량, 감사 로그
        API-->>W: 201
    end
```

### 2.3 수주 확정 (변경)
```mermaid
sequenceDiagram
    actor S as 영업담당
    participant API as 수주 확정 API
    participant DB as DB (단일 트랜잭션)
    S->>API: 확정 요청
    API->>DB: 수주 행 잠금, 상태 DRAFT 확인
    API->>DB: 라인 품목들의 품목 행 잠금 (품목ID 순)
    API->>DB: 품목별 전체 재고 합계, 예약수량 계산
    alt 어느 라인이든 수량 > 가용재고
        API-->>S: 400 INSUFFICIENT_STOCK (전체 롤백)
    else
        API->>DB: 상태 CONFIRMED, 감사 로그
        API-->>S: 200
    end
```
**왜 품목 행을 잠그나:** 두 수주가 동시에 같은 품목의 마지막 가용재고를 확정하려 하면, 둘 다 "가용 충분"으로 판단할 수 있다. 재고 행은 창고별이라 없을 수도 있고 여러 개다 → 품목 하나에 정확히 하나 있는 **품목 행**을 품목 단위 잠금 대상으로 쓴다.

### 2.4 잠금 순서 (ADR-04 확장)
`주문/원 전표 행 → 품목 행(품목ID 순) → 재고 행(품목ID, 창고ID 순)`

| 작업 | 잠그는 것 |
|---|---|
| 수주 확정 | 수주 → 품목 |
| 구매 반품 | 입고 전표 → 품목 → 재고 |
| 출고 | 수주 → 재고 (출고는 재고와 예약이 같이 줄어 가용재고 불변 → 품목 잠금 불필요) |
| 판매 반품, 입고 | 원 전표/발주 → 재고 (재고 증가 → 가용재고 감소 없음) |
| 이동 | 재고 (전체 합계 불변) |
| 조정 | 재고 (RS-06, 가용재고 검사 안 함) |

### 2.5 수불 이력 유형 추가
| 유형 | 부호 | 원천 문서 |
|---|---|---|
| SALES_RETURN | + | 판매반품 전표 |
| PURCHASE_RETURN | − | 구매반품 전표 |

### 2.6 불변식 추가
4. 모든 출고·입고 라인에 대해 `0 ≤ 반품수량 ≤ 처리수량`
5. 조정이 없는 시나리오에서 모든 품목에 대해 `가용재고 ≥ 0`

## 3. 데이터 모델 (Flyway `V2__returns_reservation.sql`)

```mermaid
erDiagram
    shipments ||--o{ sales_returns : "반품"
    shipment_lines ||--o{ sales_return_lines : ""
    sales_returns ||--|{ sales_return_lines : ""
    goods_receipts ||--o{ purchase_returns : "반품"
    goods_receipt_lines ||--o{ purchase_return_lines : ""
    purchase_returns ||--|{ purchase_return_lines : ""
    warehouses ||--o{ sales_returns : ""
    warehouses ||--o{ purchase_returns : ""

    sales_returns {
        bigint id PK
        varchar return_no UK "SR-yyyyMMdd-####"
        bigint shipment_id FK
        bigint warehouse_id FK
        date return_date
        varchar reason "필수"
        bigint created_by FK
        timestamptz created_at
    }
    sales_return_lines {
        bigint id PK
        bigint sales_return_id FK
        bigint shipment_line_id FK
        bigint item_id FK
        int quantity "CHECK > 0"
    }
    purchase_returns {
        bigint id PK
        varchar return_no UK "PR-yyyyMMdd-####"
        bigint goods_receipt_id FK
        bigint warehouse_id FK
        date return_date
        varchar reason "필수"
        bigint created_by FK
        timestamptz created_at
    }
    purchase_return_lines {
        bigint id PK
        bigint purchase_return_id FK
        bigint goods_receipt_line_id FK
        bigint item_id FK
        int quantity "CHECK > 0"
    }
```

기존 테이블 변경:
| 테이블 | 변경 |
|---|---|
| `shipment_lines` | `returned_quantity INT NOT NULL DEFAULT 0`, `CHECK (returned_quantity BETWEEN 0 AND quantity)` |
| `goods_receipt_lines` | 같은 컬럼·제약 |
| `stock_ledger` | type CHECK에 `SALES_RETURN`, `PURCHASE_RETURN` 추가, ref_type에 `SALES_RETURN`, `PURCHASE_RETURN` 추가 |
| `document_sequences` | doc_type `SR`, `PR` 사용 (CHECK가 있으면 확장) |
| `sales_order_lines` | 예약 계산용 인덱스 `(item_id)` (없으면) |

- 반품 라인 `UNIQUE(반품_id, 원 라인_id)`, `reason`은 공백 불가 CHECK.
- 처리 전표는 불변이라는 02 규칙의 예외: `returned_quantity`는 전표 내용이 아니라 **반품 누계 카운터**이며, 반품 처리로만 증가한다.
- 예약은 **테이블·컬럼을 추가하지 않는다** (ADR-19).

## 4. 화면

| ID | 화면 | 경로 | 메뉴 | 비고 |
|---|---|---|---|---|
| SCR-24 | 구매 반품 (+상세 Drawer) | `/purchase-returns` | 구매 | ALL 조회 |
| SCR-34 | 판매 반품 (+상세 Drawer) | `/sales-returns` | 판매 | ALL 조회 |

### 변경되는 기존 화면
| 화면 | 변경 |
|---|---|
| SCR-23 입고 내역 상세 Drawer | 라인에 "반품" 열(기반품 수량), **[반품 등록]** 버튼 (A, W, 반품 가능 수량이 남아 있을 때) |
| SCR-33 출고 내역 상세 Drawer | 같음 |
| SCR-31 수주 등록/수정 | 품목 선택 시 라인에 "가용 N" 표시. 수량 > 가용이면 경고(저장은 가능, 확정 시 거부됨을 안내) |
| SCR-32 수주 상세 | DRAFT일 때 라인에 가용재고 열. 확정 실패 시 서버 메시지 표시 후 재조회 |
| SCR-40 재고 현황 | "예약", "가용" 열 추가 (합계 열 오른쪽). 가용 < 0 빨간색 |
| SCR-41 수불 이력 | 유형 필터·태그에 SALES_RETURN(lime), PURCHASE_RETURN(volcano) |
| SCR-02 대시보드 | 차트 범례를 "매입(순)", "매출(순)"으로 |

### 반품 등록 모달 (판매/구매 공용 컴포넌트)
```
┌──────────────────────────────────────────────────┐
│ 판매 반품 — SH-20261207-0003                       │
│ 입고창고 [메인창고 ▾]  반품일 [2026-12-08]            │
│ 사유     [고객 단순 변심________________________]    │
│ ┌────────┬─────┬─────┬──────┬──────────┐         │
│ │ 품목    │ 출고 │ 기반품│ 가능  │ 반품수량   │         │
│ │ 노트북   │  10 │   2  │   8  │ [ 0 ]    │         │
│ └────────┴─────┴─────┴──────┴──────────┘         │
│                              [취소] [반품 등록]    │
└──────────────────────────────────────────────────┘
```
- 반품수량 기본값 0, 0인 라인은 요청에서 제외, 전부 0이면 버튼 비활성.
- 구매 반품 모달은 제목·창고 라벨("출고창고")만 다르고, 라인에 해당 창고 재고 열을 추가로 보여준다.

## 5. API 변경 (04에 추가)

### 5.1 엔드포인트
| Method | Path | 권한 | 비고 |
|---|---|---|---|
| POST | `/shipments/{id}/returns` | A, W | `{ warehouseId, returnDate, reason, lines: [{ shipmentLineId, quantity }] }` → 201 `SalesReturn` |
| GET | `/sales-returns?keyword&customerId&warehouseId&from&to` | ALL | keyword: returnNo/출고번호/고객명, from/to: returnDate |
| GET | `/sales-returns/{id}` | ALL | |
| POST | `/goods-receipts/{id}/returns` | A, W | `{ warehouseId, returnDate, reason, lines: [{ goodsReceiptLineId, quantity }] }` → 201 `PurchaseReturn`. 재고·가용 부족 시 400 INSUFFICIENT_STOCK |
| GET | `/purchase-returns?keyword&supplierId&warehouseId&from&to` | ALL | |
| GET | `/purchase-returns/{id}` | ALL | |
| POST | `/sales-orders/{id}/confirm` | A, S | **변경:** 가용재고 부족 시 400 INSUFFICIENT_STOCK. message 예: `가용재고가 부족합니다: 노트북 15인치(필요 10, 가용 4)` |

### 5.2 타입 변경 (`types.ts`)
```ts
type LedgerType = 'RECEIPT' | 'SHIPMENT' | 'TRANSFER_OUT' | 'TRANSFER_IN' | 'ADJUSTMENT'
                | 'SALES_RETURN' | 'PURCHASE_RETURN';
// LedgerEntry.refType 에 'SALES_RETURN' | 'PURCHASE_RETURN' 추가

interface Item {            // 기존 필드 + 
  reservedStock: number;    // 예약수량
  availableStock: number;   // totalStock - reservedStock (음수 가능)
}
interface StockRow {        // 기존 필드 +
  reservedQuantity: number;
  availableQuantity: number;
}

// 입고·출고 전표의 라인 (반품 대상 지정에 라인 id 필요)
interface ProcessedDocLine extends DocLine { id: number; returnedQuantity: number }
// GoodsReceipt.lines, Shipment.lines 의 타입을 ProcessedDocLine[] 로 변경

interface SalesReturn {
  id: number; returnNo: string;
  shipmentId: number; shipmentNo: string; salesOrderId: number; salesOrderNo: string;
  customerId: number; customerName: string;
  warehouseId: number; warehouseName: string; returnDate: string; reason: string;
  lines: DocLine[]; createdBy: string; createdAt: string;
}
interface PurchaseReturn {
  id: number; returnNo: string;
  goodsReceiptId: number; goodsReceiptNo: string; purchaseOrderId: number; purchaseOrderNo: string;
  supplierId: number; supplierName: string;
  warehouseId: number; warehouseName: string; returnDate: string; reason: string;
  lines: DocLine[]; createdBy: string; createdAt: string;
}
```

### 5.3 대시보드 산정 변경
- 매입(순) = 입고 금액 − 구매반품 금액 (반품수량 × 원 발주 라인 단가), 반품일 기준 월
- 매출(순) = 출고 금액 − 판매반품 금액 (반품수량 × 원 수주 라인 단가), 반품일 기준 월
- 필드명은 그대로 (`purchaseAmount`, `salesAmount`).

### 5.4 감사 로그
판매반품·구매반품 전표 CREATE (targetType `SALES_RETURN`, `PURCHASE_RETURN`).

### 5.5 시드 추가
판매 반품 2건, 구매 반품 1건 (최근 2개월 내). 시드 후에도 모든 품목 가용재고 ≥ 0.

## 6. 테스트 추가 (백엔드)
| 테스트 | 기대 결과 |
|---|---|
| 인수: 출고 10 → 판매반품 3 → 재고 +3, 같은 라인 8개 반품 시도 400 | |
| 인수: 입고 10 → 구매반품 4 → 재고 −4 | |
| 구매반품이 예약 재고를 침범 | 재고 10, 확정 수주 잔량 8 → 구매반품 3 시도 400 INSUFFICIENT_STOCK |
| 확정 시 가용 부족 | 재고 10, 확정 수주 잔량 8(가용 2) → 수량 3 수주 확정 400, 2는 성공 |
| 취소·마감 시 예약 자동 해제 | 확정 수주 취소 후 같은 수량 다른 수주 확정 성공 |
| **동시성: 동시 확정** | 재고 10, 수량 3 수주 5건 동시 확정 → 성공 3 / 400 2, 가용 1 |
| **동시성: 같은 출고 동시 반품** | 출고 10, 4개씩 5스레드 → 성공 2 / 400 3, 반품 누계 8 |
| 권한 매트릭스 | 신규 엔드포인트 6개 × 역할 4개 |
| 불변식 헬퍼 | 4·5번 불변식 추가 |

## 7. E2E 테스트 (프론트, Playwright)
- 위치 `frontend/e2e/`, 설정 `frontend/playwright.config.ts`, 브라우저 chromium만. `baseURL`은 환경변수 `E2E_BASE_URL`(기본 `http://localhost:3000`).
- 대상은 `docker compose up --build`로 띄운 전체 스택(시드 포함). 테스트는 **스스로 만든 데이터로만 검증**한다(실행할 때마다 새 발주·수주를 만들고, 시드 수량에 의존하는 단언 금지) → 같은 DB에 여러 번 돌려도 통과.
- 선택자는 역할·라벨 기반(`getByRole`, `getByLabel`, `getByText`) 우선, 필요한 곳만 `data-testid`.

| # | 시나리오 |
|---|---|
| E2E-1 | 4개 계정 로그인 → 역할별 메뉴 노출 차이, 권한 없는 경로 직접 접근 시 403 화면 |
| E2E-2 | purchase: 발주 생성(라인 2) → 확정 / warehouse: 부분입고 → 잔량 입고 → 완료 상태, 재고 현황 증가 |
| E2E-3 | sales: 가용재고보다 큰 수주 확정 → 부족 메시지 / 수량 줄여 확정 → warehouse: 출고 → 재고 현황의 예약·가용 반영 |
| E2E-4 | warehouse: E2E-3 출고 전표에서 판매 반품 → 재고 증가, 수불 이력에 SALES_RETURN |

### CI
`.github/workflows/ci.yml`에 `e2e` 잡 추가: `docker compose up -d --build` → 백엔드 로그인 응답 대기(최대 3분) → `npx playwright install --with-deps chromium` → `npx playwright test` → 실패 시 Playwright 리포트를 artifact로 업로드. 기존 backend/frontend 잡과 병렬.
