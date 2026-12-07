import { Form, Select } from 'antd'
import type { TableColumnsType } from 'antd'
import { WarningOutlined } from '@ant-design/icons'
import { Link, useNavigate } from 'react-router-dom'
import type { LedgerEntry, LedgerType, StockRow } from '../api/types'
import { Dates, Filters, Heading, Keyword, LedgerTag, ledgerTypes, ListTable, LowStockFilter, number, options, Signed, timestamp, useList } from '../components/common'
import { ItemSelect, useWarehouses, WarehouseSelect } from '../components/selects'
import type { DocumentPath } from './Documents'
import type { ReturnPath } from './Returns'

const sourcePaths: Record<LedgerEntry['refType'], DocumentPath | ReturnPath> = {
  GOODS_RECEIPT: '/goods-receipts', SHIPMENT: '/shipments', STOCK_TRANSFER: '/stock-transfers', STOCK_ADJUSTMENT: '/stock-adjustments',
  SALES_RETURN: '/sales-returns', PURCHASE_RETURN: '/purchase-returns',
}

export function Stocks() {
  const navigate = useNavigate()
  const list = useList<StockRow>('/stocks', { filterKeys: ['keyword', 'warehouseId', 'lowStockOnly'] })
  const warehouses = useWarehouses(true)
  const ledgerLink = (row: StockRow) => `/stock-ledger?itemId=${row.itemId}`
  const warehouseColumns: TableColumnsType<StockRow> = (warehouses.data ?? []).map((warehouse) => ({
    title: warehouse.name, key: `warehouse-${warehouse.id}`, align: 'right',
    render: (_, row) => number(row.byWarehouse.find((stock) => stock.warehouseId === warehouse.id)?.quantity ?? 0),
  }))
  return <>
    <Heading title="재고 현황" />
    <ListTable list={list} table={{
      rowKey: 'itemId', loading: warehouses.isFetching || list.query.isFetching,
      onRow: (row) => ({ onClick: () => navigate(ledgerLink(row)), className: 'clickable-row' }),
      columns: [
        { title: '코드', dataIndex: 'itemCode', render: (code: string, row) => <Link to={ledgerLink(row)} onClick={(event) => event.stopPropagation()}>{code}</Link> },
        { title: '품목명', dataIndex: 'itemName' },
        { title: '단위', dataIndex: 'unit' },
        ...warehouseColumns,
        { title: '합계', dataIndex: 'totalQuantity', align: 'right', render: (value: number, row) => value < row.safetyStock
          ? <span className="negative"><WarningOutlined /> {number(value)}</span> : number(value) },
        { title: '예약', dataIndex: 'reservedQuantity', align: 'right', render: (value?: number) => value === undefined ? '—' : number(value) },
        { title: '가용', dataIndex: 'availableQuantity', align: 'right', render: (value?: number) => value === undefined ? '—' :
          value < 0 ? <span className="negative">{number(value)}</span> : number(value) },
        { title: '안전재고', dataIndex: 'safetyStock', align: 'right', render: number },
      ],
    }}>
      <Filters values={list.filters} submit={list.searchFilters}>
        <Keyword placeholder="품목 코드 또는 이름" />
        <Form.Item name="warehouseId"><WarehouseSelect active={false} allowClear /></Form.Item>
        <LowStockFilter />
      </Filters>
    </ListTable>
  </>
}

export function Ledger() {
  const list = useList<LedgerEntry>('/stock-ledger', { filterKeys: ['itemId', 'warehouseId', 'type', 'from', 'to'] })
  return <>
    <Heading title="수불 이력" />
    <ListTable list={list} table={{ rowKey: 'id', columns: [
      { title: '일시', dataIndex: 'createdAt', render: timestamp },
      { title: '품목', dataIndex: 'itemName' }, { title: '창고', dataIndex: 'warehouseName' },
      { title: '유형', dataIndex: 'type', render: (type: LedgerType) => <LedgerTag type={type} /> },
      { title: '증감', dataIndex: 'quantityChange', align: 'right', render: (value: number) => <Signed value={value} /> },
      { title: '변동 후 재고', dataIndex: 'balanceAfter', align: 'right', render: number },
      { title: '원천 전표', dataIndex: 'refNo', render: (no: string, row) => <Link to={`${sourcePaths[row.refType]}?record=${row.refId}`}>{no}</Link> },
      { title: '처리자', dataIndex: 'createdBy' },
    ] }}>
      <Filters values={list.filters} submit={list.searchFilters}>
        <Form.Item name="itemId"><ItemSelect active={false} allowClear /></Form.Item>
        <Form.Item name="warehouseId"><WarehouseSelect active={false} allowClear /></Form.Item>
        <Form.Item name="type"><Select className="filter-select" placeholder="수불 유형" options={options(ledgerTypes)} allowClear /></Form.Item>
        <Dates />
      </Filters>
    </ListTable>
  </>
}
