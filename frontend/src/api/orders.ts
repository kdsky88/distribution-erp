import { useQuery } from '@tanstack/react-query'
import type { QueryClient } from '@tanstack/react-query'
import { get } from './client'
import type { Page, PurchaseOrder, SalesOrder } from './types'

export type Order = PurchaseOrder | SalesOrder
export type OrderKind = 'purchase' | 'sales'
export const orderConfig = {
  purchase: {
    path: '/purchase-orders',
    label: '발주',
    writePermission: 'purchaseOrder.write',
    processPermission: 'receipt.process',
    partner: '공급사',
    partnerId: 'supplierId',
    partnerType: 'SUPPLIER',
    document: '입고',
    documentPath: '/goods-receipts',
    process: 'receipts',
    orderId: 'purchaseOrderId',
    lineId: 'purchaseOrderLineId',
    date: 'receiptDate',
  },
  sales: {
    path: '/sales-orders',
    label: '수주',
    writePermission: 'salesOrder.write',
    processPermission: 'shipment.process',
    partner: '고객',
    partnerId: 'customerId',
    partnerType: 'CUSTOMER',
    document: '출고',
    documentPath: '/shipments',
    process: 'shipments',
    orderId: 'salesOrderId',
    lineId: 'salesOrderLineId',
    date: 'shipmentDate',
  },
} as const

export const partnerName = (order: Order) =>
  'supplierName' in order ? order.supplierName : order.customerName
export const documentHistory = (order: Order) =>
  'receipts' in order ? order.receipts : order.shipments

export function useOrder(kind: OrderKind, id?: string) {
  const { path } = orderConfig[kind]
  return useQuery({
    queryKey: [path, 'detail', id],
    enabled: Boolean(id),
    queryFn: ({ signal }) => get<Order>(`${path}/${id}`, undefined, signal),
  })
}

export async function refreshBusiness(client: QueryClient, ...paths: string[]) {
  await Promise.all(
    [...new Set(['/dashboard/summary', ...paths])].map((path) =>
      client.invalidateQueries({ queryKey: [path] }),
    ),
  )
}

// The API accepts one status at a time. Fill each page with confirmed orders first,
// then partial orders.
export async function fetchOrderPage(
  path: string,
  params: Record<string, string | number>,
  signal: AbortSignal,
): Promise<Page<Order>> {
  const { progress, page, size, ...filters } = params
  if (progress !== 'true' || filters.status)
    return get<Page<Order>>(path, { ...filters, page, size }, signal)
  const offset = Number(page) * Number(size)
  const limit = Number(size)
  const firstPage = await get<Page<Order>>(
    path,
    { ...filters, status: 'CONFIRMED', page, size },
    signal,
  )
  const partialOffset = Math.max(0, offset - firstPage.totalElements)
  const partialPageIndex = Math.floor(partialOffset / limit)
  const partialPage = await get<Page<Order>>(
    path,
    { ...filters, status: 'PARTIAL', page: partialPageIndex, size },
    signal,
  )
  const partialStart = partialOffset % limit
  const partialCount = limit - firstPage.content.length
  const partial = partialPage.content.slice(partialStart, partialStart + partialCount)
  if (partial.length < partialCount && partialPageIndex + 1 < partialPage.totalPages) {
    const next = await get<Page<Order>>(
      path,
      { ...filters, status: 'PARTIAL', page: partialPageIndex + 1, size },
      signal,
    )
    partial.push(...next.content.slice(0, partialCount - partial.length))
  }
  const totalElements = firstPage.totalElements + partialPage.totalElements
  return {
    content: [...firstPage.content, ...partial],
    page: Number(page),
    size: limit,
    totalElements,
    totalPages: Math.ceil(totalElements / limit),
  }
}
