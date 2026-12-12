import { useState } from 'react'
import { Button, Descriptions, Drawer, Form, Table } from 'antd'
import type { TableColumnsType } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router-dom'
import { get } from '../../api/client'
import type {
  DocLine,
  GoodsReceipt,
  Shipment,
  StockAdjustment,
  StockTransfer,
} from '../../api/types'
import { useAuth } from '../../auth/AuthContext'
import { can } from '../../auth/permissions'
import { DetailState, Heading, number, Signed, timestamp } from '../../components/common'
import { Dates, Filters, ListTable, useList } from '../../components/list'
import { WarehouseSelect } from '../../components/selects'
import { ReturnModal } from '../../components/ReturnModal'
import { StockOperationModal } from '../../components/StockOperationModal'

export type DocumentPath =
  '/goods-receipts' | '/shipments' | '/stock-transfers' | '/stock-adjustments'
type Document = GoodsReceipt | Shipment | StockTransfer | StockAdjustment
const configs = {
  '/goods-receipts': {
    title: '입고 내역',
    no: 'receiptNo',
    sourceId: 'purchaseOrderId',
    sourceLabel: '발주',
  },
  '/shipments': {
    title: '출고 내역',
    no: 'shipmentNo',
    sourceId: 'salesOrderId',
    sourceLabel: '수주',
  },
  '/stock-transfers': { title: '창고 이동', no: 'transferNo', sourceId: '', sourceLabel: '' },
  '/stock-adjustments': { title: '재고 조정', no: 'adjustmentNo', sourceId: '', sourceLabel: '' },
} as const

function date(row: Document) {
  if ('receiptDate' in row) return row.receiptDate
  if ('shipmentDate' in row) return row.shipmentDate
  if ('transferDate' in row) return row.transferDate
  return timestamp(row.createdAt)
}

function sourceOrder(row: Document) {
  if ('purchaseOrderId' in row)
    return <Link to={`/purchase-orders/${row.purchaseOrderId}`}>{row.purchaseOrderNo}</Link>
  if ('salesOrderId' in row)
    return <Link to={`/sales-orders/${row.salesOrderId}`}>{row.salesOrderNo}</Link>
  return undefined
}

function warehouse(row: Document) {
  return 'warehouseName' in row
    ? row.warehouseName
    : `${row.fromWarehouseName} → ${row.toWarehouseName}`
}

function DocumentDetail({
  path,
  id,
  close,
}: {
  path: DocumentPath
  id: string
  close: () => void
}) {
  const config = configs[path]
  const query = useQuery({
    queryKey: [path, 'detail', id],
    queryFn: ({ signal }) => get<Document>(`${path}/${id}`, undefined, signal),
  })
  const row = query.data
  const { user } = useAuth()
  const [returning, setReturning] = useState(false)
  const processed = row && ('receiptNo' in row || 'shipmentNo' in row) ? row : undefined
  const returnPermission = path === '/goods-receipts' ? 'purchaseReturn.write' : 'salesReturn.write'
  const canReturn =
    can(user, returnPermission) &&
    processed?.lines.some((line) => line.quantity > line.returnedQuantity)
  const columns: TableColumnsType<DocLine> = [
    { title: '코드', dataIndex: 'itemCode' },
    { title: '품목', dataIndex: 'itemName' },
    { title: '단위', dataIndex: 'unit' },
  ]
  if (row && 'adjustmentNo' in row) {
    columns.push(
      { title: '조정 전', dataIndex: 'systemQuantity', align: 'right', render: number },
      { title: '실사', dataIndex: 'countedQuantity', align: 'right', render: number },
      {
        title: '차이',
        dataIndex: 'difference',
        align: 'right',
        render: (value: number) => <Signed value={value} />,
      },
    )
  } else columns.push({ title: '수량', dataIndex: 'quantity', align: 'right', render: number })
  if (processed)
    columns.push({
      title: '반품',
      dataIndex: 'returnedQuantity',
      align: 'right',
      render: (value?: number) => (value === undefined ? '—' : number(value)),
    })
  return (
    <Drawer
      open
      onClose={close}
      width={760}
      title={row ? String(row[config.no as keyof Document]) : `${config.title} 상세`}
      extra={
        canReturn && (
          <Button type="primary" onClick={() => setReturning(true)}>
            반품 등록
          </Button>
        )
      }
    >
      {row ? (
        <>
          <Descriptions
            column={2}
            items={[
              { key: 'date', label: '일자', children: date(row) },
              { key: 'warehouse', label: '창고', children: warehouse(row) },
              { key: 'creator', label: '처리자', children: row.createdBy },
              ...(config.sourceLabel
                ? [{ key: 'source', label: config.sourceLabel, children: sourceOrder(row) }]
                : []),
              ...('reason' in row ? [{ key: 'reason', label: '사유', children: row.reason }] : []),
              ...('memo' in row ? [{ key: 'memo', label: '메모', children: row.memo || '—' }] : []),
            ]}
          />
          <Table<DocLine>
            columns={columns}
            rowKey="itemId"
            dataSource={row.lines}
            pagination={false}
          />
          {returning && processed && (
            <ReturnModal source={processed} close={() => setReturning(false)} />
          )}
        </>
      ) : (
        <DetailState pending={query.isPending} retry={() => void query.refetch()} />
      )}
    </Drawer>
  )
}

export function Documents({ path }: { path: DocumentPath }) {
  const config = configs[path]
  const { user } = useAuth()
  const canCreate =
    (path === '/stock-transfers' && can(user, 'stockTransfer.write')) ||
    (path === '/stock-adjustments' && can(user, 'stockAdjustment.write'))
  const [creating, setCreating] = useState(false)
  const [search, setSearch] = useSearchParams()
  const record = search.get('record')
  const list = useList<Document>(path, {
    filterKeys: ['warehouseId', 'from', 'to', config.sourceId],
  })
  const recordLink = (id: number) => {
    const next = new URLSearchParams(search)
    next.set('record', String(id))
    return `${path}?${next}`
  }
  const columns: TableColumnsType<Document> = [
    {
      title: '전표번호',
      dataIndex: config.no,
      render: (no: string, row) => <Link to={recordLink(row.id)}>{no}</Link>,
    },
    { title: '일자', key: 'date', render: (_, row) => date(row) },
    { title: '창고', key: 'warehouse', render: (_, row) => warehouse(row) },
    { title: '처리자', dataIndex: 'createdBy' },
  ]
  if (config.sourceId)
    columns.splice(1, 0, {
      title: config.sourceLabel,
      key: 'source',
      render: (_, row) => sourceOrder(row),
    })
  return (
    <>
      <Heading
        title={config.title}
        action={
          canCreate && (
            <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>
              등록
            </Button>
          )
        }
      />
      <ListTable list={list} table={{ rowKey: 'id', columns }}>
        <Filters values={list.filters} submit={list.searchFilters}>
          {config.sourceId && (
            <Form.Item name={config.sourceId}>
              <input type="hidden" />
            </Form.Item>
          )}
          <Form.Item name="warehouseId">
            <WarehouseSelect active={false} allowClear />
          </Form.Item>
          <Dates />
        </Filters>
      </ListTable>
      {record && (
        <DocumentDetail
          key={record}
          path={path}
          id={record}
          close={() => {
            const next = new URLSearchParams(search)
            next.delete('record')
            setSearch(next)
          }}
        />
      )}
      {creating && canCreate && (
        <StockOperationModal
          transfer={path === '/stock-transfers'}
          close={() => setCreating(false)}
        />
      )}
    </>
  )
}
