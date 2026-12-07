import { useQuery } from '@tanstack/react-query'
import { get } from './client'
import type { Page, StockRow } from './types'

export function useWarehouseStock(warehouseId?: number) {
  return useQuery({
    queryKey: ['/stocks', 'warehouse', warehouseId],
    enabled: warehouseId !== undefined,
    queryFn: async ({ signal }) => {
      const quantities = new Map<number, number>()
      for (let page = 0; ; page++) {
        const data = await get<Page<StockRow>>('/stocks', { warehouseId, page, size: 100 }, signal)
        data.content.forEach((row) => quantities.set(row.itemId, row.byWarehouse.find((warehouse) => warehouse.warehouseId === warehouseId)?.quantity ?? 0))
        if (page + 1 >= data.totalPages) return quantities
      }
    },
  })
}
