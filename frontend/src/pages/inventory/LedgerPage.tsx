import { Form, Select } from 'antd'
import { Link } from 'react-router-dom'
import type { LedgerEntry, LedgerType } from '../../api/types'
import {
  Heading,
  LedgerTag,
  ledgerTypes,
  number,
  options,
  Signed,
  timestamp,
} from '../../components/common'
import { Dates, Filters, ListTable, useList } from '../../components/list'
import { ItemSelect, WarehouseSelect } from '../../components/selects'

import type { DocumentPath } from '../../components/documents/DocumentList'
import type { ReturnPath } from '../../components/documents/ReturnList'
const sourcePaths: Record<LedgerEntry['refType'], DocumentPath | ReturnPath> = {
  GOODS_RECEIPT: '/goods-receipts',
  SHIPMENT: '/shipments',
  STOCK_TRANSFER: '/stock-transfers',
  STOCK_ADJUSTMENT: '/stock-adjustments',
  SALES_RETURN: '/sales-returns',
  PURCHASE_RETURN: '/purchase-returns',
}

export function LedgerPage() {
  const list = useList<LedgerEntry>('/stock-ledger', {
    filterKeys: ['itemId', 'warehouseId', 'type', 'from', 'to'],
  })
  return (
    <>
      <Heading title="수불 이력" />
      <ListTable
        list={list}
        table={{
          rowKey: 'id',
          columns: [
            { title: '일시', dataIndex: 'createdAt', render: timestamp },
            { title: '품목', dataIndex: 'itemName' },
            { title: '창고', dataIndex: 'warehouseName' },
            {
              title: '유형',
              dataIndex: 'type',
              render: (type: LedgerType) => <LedgerTag type={type} />,
            },
            {
              title: '증감',
              dataIndex: 'quantityChange',
              align: 'right',
              render: (value: number) => <Signed value={value} />,
            },
            { title: '변동 후 재고', dataIndex: 'balanceAfter', align: 'right', render: number },
            {
              title: '원천 전표',
              dataIndex: 'refNo',
              render: (no: string, row) => (
                <Link to={`${sourcePaths[row.refType]}?record=${row.refId}`}>{no}</Link>
              ),
            },
            { title: '처리자', dataIndex: 'createdBy' },
          ],
        }}
      >
        <Filters values={list.filters} submit={list.searchFilters}>
          <Form.Item name="itemId">
            <ItemSelect active={false} allowClear />
          </Form.Item>
          <Form.Item name="warehouseId">
            <WarehouseSelect active={false} allowClear />
          </Form.Item>
          <Form.Item name="type">
            <Select
              className="filter-select"
              placeholder="수불 유형"
              options={options(ledgerTypes)}
              allowClear
            />
          </Form.Item>
          <Dates />
        </Filters>
      </ListTable>
    </>
  )
}
