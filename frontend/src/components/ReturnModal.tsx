import { DatePicker, Form, Input, InputNumber, Modal, Table } from 'antd'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import type { Dayjs } from 'dayjs'
import { api, errorBody, showFieldErrors } from '../api/client'
import { refreshBusiness } from '../api/orders'
import { useWarehouseStock } from '../api/stock'
import type { GoodsReceipt, ProcessedDocLine, Shipment } from '../api/types'
import { DetailState, num, number, required, requiredText, today } from './common'
import { WarehouseSelect } from './selects'

type Values = {
  warehouseId: number
  returnDate: Dayjs
  reason: string
  quantities: Record<number, number>
}

export function ReturnModal({
  source,
  close,
}: {
  source: GoodsReceipt | Shipment
  close: () => void
}) {
  const purchase = 'receiptNo' in source
  const path = purchase ? '/goods-receipts' : '/shipments'
  const returnPath = purchase ? '/purchase-returns' : '/sales-returns'
  const lineKey = purchase ? 'goodsReceiptLineId' : 'shipmentLineId'
  const sourceNo = 'receiptNo' in source ? source.receiptNo : source.shipmentNo
  const [form] = Form.useForm<Values>()
  const warehouseId = Form.useWatch('warehouseId', form)
  const quantities = Form.useWatch('quantities', form)
  const stock = useWarehouseStock(purchase ? warehouseId : undefined)
  const lines = source.lines.filter((line) => line.quantity > line.returnedQuantity)
  const client = useQueryClient()
  const save = useMutation({
    mutationFn: ({ values, submitted }: { values: Values; submitted: ProcessedDocLine[] }) =>
      api.post(`${path}/${source.id}/returns`, {
        warehouseId: values.warehouseId,
        returnDate: values.returnDate.format('YYYY-MM-DD'),
        reason: values.reason.trim(),
        lines: submitted.map((line) => ({
          [lineKey]: line.id,
          quantity: values.quantities[line.id],
        })),
      }),
    onError: (error, { submitted }) => {
      showFieldErrors(form, error, (field) => {
        const match = /^lines\[(\d+)\]\./.exec(field)
        const line = match && submitted[Number(match[1])]
        return line ? `quantities[${line.id}]` : field
      })
      const code = errorBody(error)?.code
      if (purchase && code === 'INSUFFICIENT_STOCK') void stock.refetch()
      if (code === 'CONCURRENT_MODIFICATION') close()
    },
    onSuccess: async () => {
      await refreshBusiness(
        client,
        path,
        returnPath,
        '/stocks',
        '/items',
        '/stock-ledger',
        '/audit-logs',
      )
      close()
    },
  })

  return (
    <Modal
      open
      width={790}
      title={`${purchase ? '구매' : '판매'} 반품 — ${sourceNo}`}
      onCancel={close}
      closable={!save.isPending}
      keyboard={!save.isPending}
      maskClosable={!save.isPending}
      cancelButtonProps={{ disabled: save.isPending }}
      confirmLoading={save.isPending}
      okText="반품 등록"
      cancelText="취소"
      onOk={() => form.submit()}
      okButtonProps={{ disabled: !lines.some((line) => Number(quantities?.[line.id]) > 0) }}
    >
      <Form
        form={form}
        layout="vertical"
        initialValues={{
          warehouseId: source.warehouseId,
          returnDate: today(),
          quantities: Object.fromEntries(lines.map((line) => [line.id, 0])),
        }}
        onFinish={(values) => {
          const submitted = lines.filter((line) => Number(values.quantities[line.id]) > 0)
          if (submitted.length && !save.isPending) save.mutate({ values, submitted })
        }}
      >
        <div className="form-meta">
          <Form.Item label={purchase ? '출고창고' : '입고창고'} name="warehouseId" rules={required}>
            <WarehouseSelect retain={source.warehouseId} />
          </Form.Item>
          <Form.Item label="반품일" name="returnDate" rules={required}>
            <DatePicker format="YYYY-MM-DD" />
          </Form.Item>
        </div>
        <Form.Item label="사유" name="reason" rules={requiredText}>
          <Input.TextArea rows={2} />
        </Form.Item>
        {purchase && stock.isError && (
          <DetailState pending={false} retry={() => void stock.refetch()} />
        )}
        <Table<ProcessedDocLine>
          rowKey="id"
          dataSource={lines}
          pagination={false}
          loading={purchase && stock.isFetching}
          columns={[
            { title: '품목', dataIndex: 'itemName' },
            {
              title: purchase ? '입고' : '출고',
              dataIndex: 'quantity',
              align: 'right',
              render: number,
            },
            { title: '기반품', dataIndex: 'returnedQuantity', align: 'right', render: number },
            {
              title: '가능',
              key: 'remaining',
              align: 'right',
              render: (_, line) => number(line.quantity - line.returnedQuantity),
            },
            ...(purchase
              ? [
                  {
                    title: '창고 재고',
                    key: 'stock',
                    align: 'right' as const,
                    render: (_: unknown, line: ProcessedDocLine) =>
                      stock.data ? number(stock.data.get(line.itemId) ?? 0) : '—',
                  },
                ]
              : []),
            {
              title: '반품수량',
              key: 'quantity',
              align: 'right',
              render: (_, line) => {
                const max = line.quantity - line.returnedQuantity
                return (
                  <Form.Item
                    className="table-field"
                    name={['quantities', line.id]}
                    rules={[{ type: 'integer', min: 0, max }]}
                  >
                    <InputNumber {...num} max={max} aria-label={`${line.itemName} 반품수량`} />
                  </Form.Item>
                )
              },
            },
          ]}
        />
      </Form>
    </Modal>
  )
}
