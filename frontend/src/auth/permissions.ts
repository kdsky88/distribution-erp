import type { Role, User } from '../api/types'
import { useAuth } from './AuthContext'

const everyone = ['ADMIN', 'PURCHASE', 'SALES', 'WAREHOUSE'] as const
const admin = ['ADMIN'] as const
const purchase = ['ADMIN', 'PURCHASE'] as const
const sales = ['ADMIN', 'SALES'] as const
const warehouse = ['ADMIN', 'WAREHOUSE'] as const

// 04 API 권한과 07 반품 권한. 주문 write는 생성·수정·확정·취소·마감을 포함한다.
const permissions = {
  'auth.read': everyone,
  'dashboard.read': everyone,
  'user.read': admin,
  'user.write': admin,
  'auditLog.read': admin,
  'item.read': everyone,
  'item.write': admin,
  'partner.read': everyone,
  'partner.write': admin,
  'warehouse.read': everyone,
  'warehouse.write': admin,
  'purchaseOrder.read': everyone,
  'purchaseOrder.write': purchase,
  'salesOrder.read': everyone,
  'salesOrder.write': sales,
  'receipt.read': everyone,
  'receipt.process': warehouse,
  'shipment.read': everyone,
  'shipment.process': warehouse,
  'stock.read': everyone,
  'stockLedger.read': everyone,
  'stockTransfer.read': everyone,
  'stockTransfer.write': warehouse,
  'stockAdjustment.read': everyone,
  'stockAdjustment.write': warehouse,
  'purchaseReturn.read': everyone,
  'purchaseReturn.write': warehouse,
  'salesReturn.read': everyone,
  'salesReturn.write': warehouse,
} satisfies Record<string, readonly Role[]>

export type Permission = keyof typeof permissions

export function can(user: User | undefined, permission: Permission): boolean {
  const allowed: readonly Role[] = permissions[permission]
  return Boolean(user && allowed.includes(user.role))
}

export function useCan(permission: Permission): boolean {
  return can(useAuth().user, permission)
}
