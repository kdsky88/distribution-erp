import { Form } from 'antd'
import type { TableColumnsType } from 'antd'
import { WarningOutlined } from '@ant-design/icons'
import { Link, useNavigate } from 'react-router-dom'
import type { StockRow } from '../../api/types'
import { Heading, number } from '../../components/common'
import { Filters, Keyword, ListTable, LowStockFilter, useList } from '../../components/list'
import { useWarehouses, WarehouseSelect } from '../../components/selects'

export function StocksPage() {
  const navigate = useNavigate()
  const list = useList<StockRow>('/stocks', {
    filterKeys: ['keyword', 'warehouseId', 'lowStockOnly'],
  })
  const warehouses = useWarehouses(true)
  const ledgerLink = (row: StockRow) => `/stock-ledger?itemId=${row.itemId}`
  const warehouseColumns: TableColumnsType<StockRow> = (warehouses.data ?? []).map((warehouse) => ({
    title: warehouse.name,
    key: `warehouse-${warehouse.id}`,
    align: 'right',
    render: (_, row) =>
      number(row.byWarehouse.find((stock) => stock.warehouseId === warehouse.id)?.quantity ?? 0),
  }))
  return (
    <>
      <Heading title="재고 현황" />
      <ListTable
        list={list}
        table={{
          rowKey: 'itemId',
          loading: warehouses.isFetching || list.query.isFetching,
          onRow: (row) => ({
            onClick: () => navigate(ledgerLink(row)),
            className: 'clickable-row',
          }),
          columns: [
            {
              title: '코드',
              dataIndex: 'itemCode',
              render: (code: string, row) => (
                <Link to={ledgerLink(row)} onClick={(event) => event.stopPropagation()}>
                  {code}
                </Link>
              ),
            },
            { title: '품목명', dataIndex: 'itemName' },
            { title: '단위', dataIndex: 'unit' },
            ...warehouseColumns,
            {
              title: '합계',
              dataIndex: 'totalQuantity',
              align: 'right',
              render: (value: number, row) =>
                value < row.safetyStock ? (
                  <span className="negative">
                    <WarningOutlined /> {number(value)}
                  </span>
                ) : (
                  number(value)
                ),
            },
            {
              title: '예약',
              dataIndex: 'reservedQuantity',
              align: 'right',
              render: (value?: number) => (value === undefined ? '—' : number(value)),
            },
            {
              title: '가용',
              dataIndex: 'availableQuantity',
              align: 'right',
              render: (value?: number) =>
                value === undefined ? (
                  '—'
                ) : value < 0 ? (
                  <span className="negative">{number(value)}</span>
                ) : (
                  number(value)
                ),
            },
            { title: '안전재고', dataIndex: 'safetyStock', align: 'right', render: number },
          ],
        }}
      >
        <Filters values={list.filters} submit={list.searchFilters}>
          <Keyword placeholder="품목 코드 또는 이름" />
          <Form.Item name="warehouseId">
            <WarehouseSelect active={false} allowClear />
          </Form.Item>
          <LowStockFilter />
        </Filters>
      </ListTable>
    </>
  )
}
