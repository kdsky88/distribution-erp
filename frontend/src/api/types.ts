export type Role = 'ADMIN' | 'PURCHASE' | 'SALES' | 'WAREHOUSE'
export type PartnerType = 'SUPPLIER' | 'CUSTOMER' | 'BOTH'
export type OrderStatus = 'DRAFT' | 'CONFIRMED' | 'PARTIAL' | 'COMPLETED' | 'CLOSED' | 'CANCELLED'
export type LedgerType =
  | 'RECEIPT'
  | 'SHIPMENT'
  | 'TRANSFER_OUT'
  | 'TRANSFER_IN'
  | 'ADJUSTMENT'
  | 'SALES_RETURN'
  | 'PURCHASE_RETURN'
export type AuditAction =
  | 'CREATE'
  | 'UPDATE'
  | 'DEACTIVATE'
  | 'CONFIRM'
  | 'CANCEL'
  | 'CLOSE'
  | 'LOGIN_SUCCESS'
  | 'LOGIN_FAILURE'

export interface Page<T> {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export interface User {
  id: number
  username: string
  name: string
  role: Role
  active: boolean
  createdAt: string
}

export interface Item {
  id: number
  code: string
  name: string
  unit: string
  purchasePrice: number
  salesPrice: number
  safetyStock: number
  reservedStock: number
  availableStock: number
  totalStock: number // 전 창고 합계 (조회 전용)
  active: boolean
  createdAt: string
}
export interface Partner {
  id: number
  name: string
  type: PartnerType
  businessNo: string
  contactName?: string
  phone?: string
  email?: string
  active: boolean
  createdAt: string
}
export interface Warehouse {
  id: number
  code: string
  name: string
  address?: string
  active: boolean
}

export interface StockRow {
  itemId: number
  itemCode: string
  itemName: string
  unit: string
  safetyStock: number
  totalQuantity: number
  reservedQuantity: number
  availableQuantity: number
  byWarehouse: { warehouseId: number; warehouseName: string; quantity: number }[]
}
export interface LedgerEntry {
  id: number
  itemId: number
  itemName: string
  warehouseId: number
  warehouseName: string
  type: LedgerType
  quantityChange: number
  balanceAfter: number
  refType:
    | 'GOODS_RECEIPT'
    | 'SHIPMENT'
    | 'STOCK_TRANSFER'
    | 'STOCK_ADJUSTMENT'
    | 'SALES_RETURN'
    | 'PURCHASE_RETURN'
  refId: number
  refNo: string // 원천 전표 번호 (화면 링크용)
  createdBy: string
  createdAt: string
}

export interface OrderLine {
  id: number
  lineNo: number
  itemId: number
  itemCode: string
  itemName: string
  unit: string
  quantity: number
  unitPrice: number
  amount: number
  processedQuantity: number // PO: 입고 누계, SO: 출고 누계
  remainingQuantity: number
}
export interface DocSummary {
  id: number
  no: string
  date: string
  warehouseName: string
  totalQuantity: number
}

export interface PurchaseOrder {
  id: number
  orderNo: string
  supplierId: number
  supplierName: string
  orderDate: string
  dueDate?: string
  status: OrderStatus
  totalAmount: number
  memo?: string
  lines: OrderLine[] // 목록 응답에서는 빈 배열
  receipts: DocSummary[] // 목록 응답에서는 빈 배열
  createdBy: string
  createdAt: string
  version: number
}
export interface SalesOrder {
  id: number
  orderNo: string
  customerId: number
  customerName: string
  orderDate: string
  dueDate?: string
  status: OrderStatus
  totalAmount: number
  memo?: string
  lines: OrderLine[]
  shipments: DocSummary[]
  createdBy: string
  createdAt: string
  version: number
}

export interface DocLine {
  itemId: number
  itemCode: string
  itemName: string
  unit: string
  quantity: number
}
export interface ProcessedDocLine extends DocLine {
  id: number
  returnedQuantity: number
}
export interface GoodsReceipt {
  id: number
  receiptNo: string
  purchaseOrderId: number
  purchaseOrderNo: string
  warehouseId: number
  warehouseName: string
  receiptDate: string
  lines: ProcessedDocLine[]
  createdBy: string
  createdAt: string
}
export interface Shipment {
  id: number
  shipmentNo: string
  salesOrderId: number
  salesOrderNo: string
  warehouseId: number
  warehouseName: string
  shipmentDate: string
  lines: ProcessedDocLine[]
  createdBy: string
  createdAt: string
}
export interface StockTransfer {
  id: number
  transferNo: string
  fromWarehouseId: number
  fromWarehouseName: string
  toWarehouseId: number
  toWarehouseName: string
  transferDate: string
  memo?: string
  lines: DocLine[]
  createdBy: string
  createdAt: string
}
export interface StockAdjustment {
  id: number
  adjustmentNo: string
  warehouseId: number
  warehouseName: string
  reason: string
  lines: (DocLine & { systemQuantity: number; countedQuantity: number; difference: number })[]
  createdBy: string
  createdAt: string // DocLine.quantity = difference
}

export interface AuditLog {
  id: number
  userId?: number
  username: string
  action: AuditAction
  targetType: string
  targetId?: number
  detail?: Record<string, unknown>
  createdAt: string
}

export interface DashboardSummary {
  itemCount: number
  partnerCount: number
  warehouseCount: number
  openPurchaseOrders: number // CONFIRMED + PARTIAL
  openSalesOrders: number
  lowStockItems: StockRow[] // 최대 10건
  monthly: { month: string; purchaseAmount: number; salesAmount: number }[] // 최근 6개월, "2026-12"
}

export interface SalesReturn {
  id: number
  returnNo: string
  shipmentId: number
  shipmentNo: string
  salesOrderId: number
  salesOrderNo: string
  customerId: number
  customerName: string
  warehouseId: number
  warehouseName: string
  returnDate: string
  reason: string
  lines: DocLine[]
  createdBy: string
  createdAt: string
}
export interface PurchaseReturn {
  id: number
  returnNo: string
  goodsReceiptId: number
  goodsReceiptNo: string
  purchaseOrderId: number
  purchaseOrderNo: string
  supplierId: number
  supplierName: string
  warehouseId: number
  warehouseName: string
  returnDate: string
  reason: string
  lines: DocLine[]
  createdBy: string
  createdAt: string
}
