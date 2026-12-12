import { Descriptions, Drawer, Form, Table } from 'antd'
import { useQuery } from '@tanstack/react-query'
import { Link, useSearchParams } from 'react-router-dom'
import { get } from '../../api/client'
import type { DocLine, PurchaseReturn, SalesReturn } from '../../api/types'
import { DetailState, Heading, number, timestamp } from '../../components/common'
import { Dates, Filters, Keyword, ListTable, useList } from '../../components/list'
import { PartnerSelect, WarehouseSelect } from '../../components/selects'

export type ReturnPath = '/purchase-returns' | '/sales-returns'
type Return = PurchaseReturn | SalesReturn

function partner(row: Return) {
  return 'supplierName' in row ? row.supplierName : row.customerName
}

function source(row: Return) {
  return 'goodsReceiptNo' in row ? (
    <Link to={`/goods-receipts?record=${row.goodsReceiptId}`}>{row.goodsReceiptNo}</Link>
  ) : (
    <Link to={`/shipments?record=${row.shipmentId}`}>{row.shipmentNo}</Link>
  )
}

function order(row: Return) {
  return 'purchaseOrderNo' in row ? (
    <Link to={`/purchase-orders/${row.purchaseOrderId}`}>{row.purchaseOrderNo}</Link>
  ) : (
    <Link to={`/sales-orders/${row.salesOrderId}`}>{row.salesOrderNo}</Link>
  )
}

function ReturnDetail({ path, id, close }: { path: ReturnPath; id: string; close: () => void }) {
  const query = useQuery({
    queryKey: [path, 'detail', id],
    queryFn: ({ signal }) => get<Return>(`${path}/${id}`, undefined, signal),
  })
  const row = query.data
  return (
    <Drawer open width={760} title={row?.returnNo ?? '반품 상세'} onClose={close}>
      {row ? (
        <>
          <Descriptions
            column={2}
            items={[
              { key: 'source', label: '원 전표', children: source(row) },
              { key: 'order', label: '원 주문', children: order(row) },
              { key: 'partner', label: '거래처', children: partner(row) },
              { key: 'warehouse', label: '창고', children: row.warehouseName },
              { key: 'date', label: '반품일', children: row.returnDate },
              { key: 'actor', label: '처리자', children: row.createdBy },
              { key: 'created', label: '등록 일시', children: timestamp(row.createdAt) },
              { key: 'reason', label: '사유', children: row.reason },
            ]}
          />
          <Table<DocLine>
            rowKey="itemId"
            dataSource={row.lines}
            pagination={false}
            columns={[
              { title: '코드', dataIndex: 'itemCode' },
              { title: '품목', dataIndex: 'itemName' },
              { title: '단위', dataIndex: 'unit' },
              { title: '반품수량', dataIndex: 'quantity', align: 'right', render: number },
            ]}
          />
        </>
      ) : (
        <DetailState pending={query.isPending} retry={() => void query.refetch()} />
      )}
    </Drawer>
  )
}

export function Returns({ path }: { path: ReturnPath }) {
  const purchase = path === '/purchase-returns'
  const title = purchase ? '구매 반품' : '판매 반품'
  const partnerKey = purchase ? 'supplierId' : 'customerId'
  const list = useList<Return>(path, {
    filterKeys: ['keyword', partnerKey, 'warehouseId', 'from', 'to'],
  })
  const [search, setSearch] = useSearchParams()
  const record = search.get('record')
  return (
    <>
      <Heading title={title} />
      <ListTable
        list={list}
        table={{
          rowKey: 'id',
          columns: [
            {
              title: '반품번호',
              dataIndex: 'returnNo',
              render: (no: string, row) => {
                const next = new URLSearchParams(search)
                next.set('record', String(row.id))
                return <Link to={`${path}?${next}`}>{no}</Link>
              },
            },
            { title: '반품일', dataIndex: 'returnDate' },
            { title: '원 전표', key: 'source', render: (_, row) => source(row) },
            {
              title: purchase ? '공급사' : '고객',
              key: 'partner',
              render: (_, row) => partner(row),
            },
            { title: '창고', dataIndex: 'warehouseName' },
            { title: '사유', dataIndex: 'reason', ellipsis: true },
            { title: '처리자', dataIndex: 'createdBy' },
          ],
        }}
      >
        <Filters values={list.filters} submit={list.searchFilters}>
          <Keyword placeholder="반품번호·원 전표·거래처" />
          <Form.Item name={partnerKey}>
            <PartnerSelect type={purchase ? 'SUPPLIER' : 'CUSTOMER'} active={false} allowClear />
          </Form.Item>
          <Form.Item name="warehouseId">
            <WarehouseSelect active={false} allowClear />
          </Form.Item>
          <Dates />
        </Filters>
      </ListTable>
      {record && (
        <ReturnDetail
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
    </>
  )
}
