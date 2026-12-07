export type Page<T> = {
  content: T[]
  page: number
  size: number
  totalElements: number
  totalPages: number
}

export type ApiError = {
  status: number
  code: 'VALIDATION_ERROR' | 'UNAUTHORIZED' | 'FORBIDDEN' | 'NOT_FOUND' | 'CONFLICT' | 'INSUFFICIENT_STOCK' | 'INTERNAL_ERROR'
  message: string
}

export type User = { id: number; username: string; name: string; role: 'ADMIN' | 'STAFF' }
export type LoginRequest = { username: string; password: string }
export type LoginResponse = { accessToken: string; user: User }

export type Item = {
  id: number
  code: string
  name: string
  unit: string
  unitPrice: number
  safetyStock: number
  currentStock: number
  createdAt: string
}
export type ItemRequest = Pick<Item, 'code' | 'name' | 'unit' | 'unitPrice' | 'safetyStock'>

export type PartnerType = 'CUSTOMER' | 'SUPPLIER'
export type Partner = {
  id: number
  name: string
  type: PartnerType
  businessNo: string
  contact: string
  phone: string
  email: string
  createdAt: string
}
export type PartnerRequest = Omit<Partner, 'id' | 'createdAt'>

export type MovementType = 'IN' | 'OUT' | 'ADJUST'
export type StockMovement = {
  id: number
  itemId: number
  itemName: string
  type: MovementType
  quantity: number
  note: string
  createdBy: string
  createdAt: string
}
export type StockMovementRequest = Pick<StockMovement, 'itemId' | 'type' | 'quantity' | 'note'>

export type OrderStatus = 'DRAFT' | 'CONFIRMED' | 'SHIPPED' | 'CANCELLED'
export type OrderLine = {
  id: number
  itemId: number
  itemName: string
  quantity: number
  unitPrice: number
  amount: number
}
export type Order = {
  id: number
  orderNo: string
  partnerId: number
  partnerName: string
  orderDate: string
  status: OrderStatus
  totalAmount: number
  lines: OrderLine[]
  createdAt: string
}
export type OrderRequest = {
  partnerId: number
  orderDate: string
  lines: Pick<OrderLine, 'itemId' | 'quantity' | 'unitPrice'>[]
}

export type DashboardSummary = {
  itemCount: number
  partnerCount: number
  lowStockItems: Item[]
  monthlySales: { month: string; amount: number }[]
  orderStatusCounts: Record<OrderStatus, number>
}
