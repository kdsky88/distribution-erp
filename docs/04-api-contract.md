# 04. API 계약

프론트(`frontend/`)와 백엔드(`backend/`)가 공유하는 단일 기준. **변경은 팀장 승인 후 이 문서부터 수정**한다.
구현 후에는 springdoc Swagger UI(`/swagger-ui.html`)가 이 문서와 일치해야 한다.

## 0. 공통

### 기본
| 항목 | 규칙 |
|---|---|
| Base URL | `http://localhost:8080/api` (프론트 dev `5173`, Vite proxy `/api` → `8080`) |
| 인증 | `Authorization: Bearer <JWT>` — `POST /auth/login` 외 전부 필요. 만료 8시간, 리프레시 토큰 없음 |
| 형식 | JSON, 필드명 camelCase, enum은 대문자 문자열 |
| 날짜 | 업무일자 `"2026-12-07"`, 시각 `"2026-12-07T10:00:00+09:00"` (ISO-8601) |
| 금액·수량 | 정수 (금액은 원 단위) |
| 삭제 | DELETE 엔드포인트 없음. 기준정보·사용자는 `active=false`로 비활성화 |

### 응답 코드
| 코드 | 사용 |
|---|---|
| 200 | 조회, 수정, 상태 변경 |
| 201 | 생성 (본문에 생성된 리소스) |
| 400 | 입력값 오류, 재고 부족 |
| 401 | 토큰 없음/만료/로그인 실패 |
| 403 | 역할 권한 없음 |
| 404 | 리소스 없음 |
| 409 | 중복, 허용되지 않는 상태 전이, 동시 수정 충돌 |

### 목록 (페이지네이션)
요청: `?page=0&size=20` (size 최대 100, 기본 정렬 최신순). 응답:
```json
{ "content": [], "page": 0, "size": 20, "totalElements": 42, "totalPages": 3 }
```
기간 필터는 `from`, `to` (업무일자 기준, 양 끝 포함).

### 에러
```json
{
  "status": 400,
  "code": "VALIDATION_ERROR",
  "message": "입력값을 확인하세요.",
  "fieldErrors": [{ "field": "lines[0].quantity", "message": "1 이상이어야 합니다." }]
}
```
`fieldErrors`는 `VALIDATION_ERROR`일 때만. 프론트는 `message`를 그대로 사용자에게 보여준다.

| code | status | 의미 |
|---|---|---|
| VALIDATION_ERROR | 400 | 형식·범위 오류, 잔량 초과, 비활성 기준정보 선택 등 |
| INSUFFICIENT_STOCK | 400 | 출고·이동 시 창고 재고 부족 |
| UNAUTHORIZED | 401 | 인증 실패 |
| FORBIDDEN | 403 | 권한 없음 |
| NOT_FOUND | 404 | |
| DUPLICATE | 409 | 코드·사업자번호·username 중복 |
| INVALID_STATUS | 409 | 현재 상태에서 불가능한 동작 |
| CONCURRENT_MODIFICATION | 409 | `version` 불일치 (다른 사용자가 먼저 수정) |
| INTERNAL_ERROR | 500 | |

### 역할 표기
아래 표의 "권한" 열: `ALL`=로그인 사용자 전체, `A`=ADMIN, `P`=PURCHASE, `S`=SALES, `W`=WAREHOUSE.

---

## 1. 인증
| Method | Path | 권한 | Body → Response |
|---|---|---|---|
| POST | `/auth/login` | 공개 | `{ username, password }` → `{ accessToken, user: User }` |
| GET | `/auth/me` | ALL | → `User` |

로그인 실패·비활성 사용자는 동일하게 401 (어느 쪽인지 노출하지 않음).

## 2. 사용자 (SYS-02)
| Method | Path | 권한 | 비고 |
|---|---|---|---|
| GET | `/users?keyword&role&active` | A | keyword: username/name |
| GET | `/users/{id}` | A | |
| POST | `/users` | A | `{ username, password, name, role }` |
| PUT | `/users/{id}` | A | `{ name, role, active, password? }` password는 넣을 때만 변경 |

자기 자신을 비활성화하거나 ADMIN 역할을 해제할 수 없음 → 400.

## 3. 기준정보 (MD)
| Method | Path | 권한 |
|---|---|---|
| GET | `/items?keyword&active` | ALL |
| GET | `/items/{id}` | ALL |
| POST | `/items` | A |
| PUT | `/items/{id}` | A |
| GET | `/partners?keyword&type&active` | ALL |
| GET | `/partners/{id}` | ALL |
| POST | `/partners` | A |
| PUT | `/partners/{id}` | A |
| GET | `/warehouses?active` | ALL (페이지네이션 없이 배열) |
| GET | `/warehouses/{id}` | ALL |
| POST | `/warehouses` | A |
| PUT | `/warehouses/{id}` | A |

- keyword: 품목 code/name, 거래처 name/businessNo 부분일치.
- `partners?type=SUPPLIER`는 SUPPLIER+BOTH, `type=CUSTOMER`는 CUSTOMER+BOTH를 반환 (선택 목록용).
- code는 생성 후 변경 불가(PUT body에서 무시).

## 4. 재고 (INV)
| Method | Path | 권한 | 비고 |
|---|---|---|---|
| GET | `/stocks?keyword&warehouseId&lowStockOnly` | ALL | 품목별 재고 + 창고별 분포 (페이지네이션) |
| GET | `/stock-ledger?itemId&warehouseId&type&from&to` | ALL | 수불 이력 |
| GET | `/stock-transfers?warehouseId&from&to` | ALL | warehouseId: 출발 또는 도착 |
| GET | `/stock-transfers/{id}` | ALL | |
| POST | `/stock-transfers` | A, W | `{ fromWarehouseId, toWarehouseId, transferDate, memo?, lines: [{ itemId, quantity }] }` |
| GET | `/stock-adjustments?warehouseId&from&to` | ALL | |
| GET | `/stock-adjustments/{id}` | ALL | |
| POST | `/stock-adjustments` | A, W | `{ warehouseId, reason, lines: [{ itemId, countedQuantity }] }` |

- `/stocks?warehouseId=` 지정 시 그 창고에 재고가 있는(행이 있는) 품목만, `lowStockOnly=true`는 `totalQuantity < safetyStock`.
- 조정: 서버가 현재 재고를 읽어 `difference` 계산, difference가 0인 라인 있으면 400.

## 5. 구매 (PO)
| Method | Path | 권한 | 비고 |
|---|---|---|---|
| GET | `/purchase-orders?keyword&status&supplierId&from&to` | ALL | keyword: orderNo/공급사명, from/to: orderDate |
| GET | `/purchase-orders/{id}` | ALL | 라인 + 입고 전표 요약 포함 |
| POST | `/purchase-orders` | A, P | `PurchaseOrderRequest` → DRAFT |
| PUT | `/purchase-orders/{id}` | A, P | `PurchaseOrderRequest` + `version`. DRAFT만, 라인 전체 교체 |
| POST | `/purchase-orders/{id}/confirm` | A, P | DRAFT → CONFIRMED |
| POST | `/purchase-orders/{id}/cancel` | A, P | DRAFT, 입고 0건 CONFIRMED → CANCELLED |
| POST | `/purchase-orders/{id}/close` | A, P | PARTIAL → CLOSED |
| POST | `/purchase-orders/{id}/receipts` | A, W | 입고 처리 → 201 `GoodsReceipt` |
| GET | `/goods-receipts?purchaseOrderId&warehouseId&from&to` | ALL | |
| GET | `/goods-receipts/{id}` | ALL | |

```ts
PurchaseOrderRequest = {
  supplierId: number; orderDate: string; dueDate?: string; memo?: string;
  version?: number;                      // PUT에서 필수
  lines: { itemId: number; quantity: number; unitPrice: number }[]   // 1개 이상, itemId 중복 불가
}
ReceiptRequest = {
  warehouseId: number; receiptDate: string;
  lines: { purchaseOrderLineId: number; quantity: number }[]          // quantity ≤ 라인 잔량
}
```
- unitPrice 기본값(품목 purchasePrice)은 프론트가 채운다. 서버는 받은 값을 저장.
- 공급사는 SUPPLIER/BOTH + active, 품목·창고는 active여야 함.

## 6. 판매 (SO)
구매와 대칭.

| Method | Path | 권한 | 비고 |
|---|---|---|---|
| GET | `/sales-orders?keyword&status&customerId&from&to` | ALL | |
| GET | `/sales-orders/{id}` | ALL | 라인 + 출고 전표 요약 |
| POST | `/sales-orders` | A, S | `SalesOrderRequest` (customerId, 그 외 PO와 동일) |
| PUT | `/sales-orders/{id}` | A, S | DRAFT만, `version` 필수 |
| POST | `/sales-orders/{id}/confirm` | A, S | |
| POST | `/sales-orders/{id}/cancel` | A, S | |
| POST | `/sales-orders/{id}/close` | A, S | |
| POST | `/sales-orders/{id}/shipments` | A, W | `{ warehouseId, shipmentDate, lines: [{ salesOrderLineId, quantity }] }` → 201 `Shipment`. 재고 부족 시 400 INSUFFICIENT_STOCK, 전체 롤백 |
| GET | `/shipments?salesOrderId&warehouseId&from&to` | ALL | |
| GET | `/shipments/{id}` | ALL | |

unitPrice 기본값은 품목 salesPrice.

## 7. 감사 로그 (SYS-03)
| Method | Path | 권한 |
|---|---|---|
| GET | `/audit-logs?userId&action&targetType&targetId&from&to` | A |

## 8. 대시보드 (DB-01)
| Method | Path | 권한 |
|---|---|---|
| GET | `/dashboard/summary` | ALL |

---

## 9. 타입 정의
프론트 `src/api/types.ts`에 그대로 옮긴다.

```ts
type Role = 'ADMIN' | 'PURCHASE' | 'SALES' | 'WAREHOUSE';
type PartnerType = 'SUPPLIER' | 'CUSTOMER' | 'BOTH';
type OrderStatus = 'DRAFT' | 'CONFIRMED' | 'PARTIAL' | 'COMPLETED' | 'CLOSED' | 'CANCELLED';
type LedgerType = 'RECEIPT' | 'SHIPMENT' | 'TRANSFER_OUT' | 'TRANSFER_IN' | 'ADJUSTMENT';
type AuditAction = 'CREATE' | 'UPDATE' | 'DEACTIVATE' | 'CONFIRM' | 'CANCEL' | 'CLOSE'
                 | 'LOGIN_SUCCESS' | 'LOGIN_FAILURE';

interface Page<T> { content: T[]; page: number; size: number; totalElements: number; totalPages: number }

interface User { id: number; username: string; name: string; role: Role; active: boolean; createdAt: string }

interface Item {
  id: number; code: string; name: string; unit: string;
  purchasePrice: number; salesPrice: number; safetyStock: number;
  totalStock: number;            // 전 창고 합계 (조회 전용)
  active: boolean; createdAt: string;
}
interface Partner {
  id: number; name: string; type: PartnerType; businessNo: string;
  contactName?: string; phone?: string; email?: string; active: boolean; createdAt: string;
}
interface Warehouse { id: number; code: string; name: string; address?: string; active: boolean }

interface StockRow {
  itemId: number; itemCode: string; itemName: string; unit: string; safetyStock: number;
  totalQuantity: number;
  byWarehouse: { warehouseId: number; warehouseName: string; quantity: number }[];
}
interface LedgerEntry {
  id: number; itemId: number; itemName: string; warehouseId: number; warehouseName: string;
  type: LedgerType; quantityChange: number; balanceAfter: number;
  refType: 'GOODS_RECEIPT' | 'SHIPMENT' | 'STOCK_TRANSFER' | 'STOCK_ADJUSTMENT';
  refId: number; refNo: string;  // 원천 전표 번호 (화면 링크용)
  createdBy: string; createdAt: string;
}

interface OrderLine {
  id: number; lineNo: number; itemId: number; itemCode: string; itemName: string; unit: string;
  quantity: number; unitPrice: number; amount: number;
  processedQuantity: number;     // PO: 입고 누계, SO: 출고 누계
  remainingQuantity: number;
}
interface DocSummary { id: number; no: string; date: string; warehouseName: string; totalQuantity: number }

interface PurchaseOrder {
  id: number; orderNo: string; supplierId: number; supplierName: string;
  orderDate: string; dueDate?: string; status: OrderStatus; totalAmount: number; memo?: string;
  lines: OrderLine[];            // 목록 응답에서는 빈 배열
  receipts: DocSummary[];        // 목록 응답에서는 빈 배열
  createdBy: string; createdAt: string; version: number;
}
interface SalesOrder {
  id: number; orderNo: string; customerId: number; customerName: string;
  orderDate: string; dueDate?: string; status: OrderStatus; totalAmount: number; memo?: string;
  lines: OrderLine[]; shipments: DocSummary[];
  createdBy: string; createdAt: string; version: number;
}

interface DocLine { itemId: number; itemCode: string; itemName: string; unit: string; quantity: number }
interface GoodsReceipt {
  id: number; receiptNo: string; purchaseOrderId: number; purchaseOrderNo: string;
  warehouseId: number; warehouseName: string; receiptDate: string;
  lines: DocLine[]; createdBy: string; createdAt: string;
}
interface Shipment {
  id: number; shipmentNo: string; salesOrderId: number; salesOrderNo: string;
  warehouseId: number; warehouseName: string; shipmentDate: string;
  lines: DocLine[]; createdBy: string; createdAt: string;
}
interface StockTransfer {
  id: number; transferNo: string; fromWarehouseId: number; fromWarehouseName: string;
  toWarehouseId: number; toWarehouseName: string; transferDate: string; memo?: string;
  lines: DocLine[]; createdBy: string; createdAt: string;
}
interface StockAdjustment {
  id: number; adjustmentNo: string; warehouseId: number; warehouseName: string; reason: string;
  lines: (DocLine & { systemQuantity: number; countedQuantity: number; difference: number })[];
  createdBy: string; createdAt: string;    // DocLine.quantity = difference
}

interface AuditLog {
  id: number; userId?: number; username: string; action: AuditAction;
  targetType: string; targetId?: number; detail?: Record<string, unknown>; createdAt: string;
}

interface DashboardSummary {
  itemCount: number; partnerCount: number; warehouseCount: number;
  openPurchaseOrders: number;    // CONFIRMED + PARTIAL
  openSalesOrders: number;
  lowStockItems: StockRow[];     // 최대 10건
  monthly: { month: string; purchaseAmount: number; salesAmount: number }[];  // 최근 6개월, "2026-12"
}
```

### 월별 매입/매출 산정
- 매입 = 해당 월 입고 전표 수량 × 발주 라인 단가 합계
- 매출 = 해당 월 출고 전표 수량 × 수주 라인 단가 합계
- (주문 금액이 아니라 실제 입고·출고 기준 — 부분처리·마감을 정확히 반영)

## 10. 시드 데이터 (dev 프로파일)
| 계정 | 비밀번호 | 역할 |
|---|---|---|
| admin | admin1234 | ADMIN |
| purchase | purchase1234 | PURCHASE |
| sales | sales1234 | SALES |
| warehouse | warehouse1234 | WAREHOUSE |

창고 3개(메인/부산/대전), 품목 15개, 거래처 10개(공급사·고객·겸용), 최근 6개월에 걸친 발주·입고·수주·출고·이동·조정 이력 — 대시보드가 비어 보이지 않을 만큼. 안전재고 미달 품목 2~3개 포함.
