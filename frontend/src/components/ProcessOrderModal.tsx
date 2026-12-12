import { useEffect, useMemo } from 'react'
import { DatePicker, Form, InputNumber, Modal, Table } from 'antd'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import type { Dayjs } from 'dayjs'
import { api, errorBody, showFieldErrors } from '../api/client'
import { orderConfig, refreshBusiness } from '../api/orders'
import type { Order, OrderKind } from '../api/orders'
import { useWarehouseStock } from '../api/stock'
import type { OrderLine } from '../api/types'
import { DetailState, num, number, required, today } from './common'
import { WarehouseSelect } from './selects'

type Values = { warehouseId: number; date: Dayjs; quantities: Record<number, number | null> }

export function ProcessOrderModal({
  kind,
  order,
  close,
}: {
  kind: OrderKind
  order: Order
  close: () => void
}) {
  const config = orderConfig[kind]
  const shipping = kind === 'sales'
  const [form] = Form.useForm<Values>()
  const warehouseId = Form.useWatch('warehouseId', form)
  const quantities = Form.useWatch('quantities', form)
  const stock = useWarehouseStock(shipping ? warehouseId : undefined)
  const lines = useMemo(
    () => order.lines.filter((line) => line.remainingQuantity > 0),
    [order.lines],
  )
  const client = useQueryClient()

  useEffect(() => {
    if (shipping && stock.data) {
      form.setFieldValue(
        'quantities',
        Object.fromEntries(
          lines.map((line) => [
            line.id,
            Math.min(line.remainingQuantity, stock.data?.get(line.itemId) ?? 0),
          ]),
        ),
      )
    }
  }, [form, lines, shipping, stock.data])

  const save = useMutation({
    mutationFn: ({ values, submitted }: { values: Values; submitted: OrderLine[] }) =>
      api.post(`${config.path}/${order.id}/${config.process}`, {
        warehouseId: values.warehouseId,
        [config.date]: values.date.format('YYYY-MM-DD'),
        lines: submitted.map((line) => ({
          [config.lineId]: line.id,
          quantity: values.quantities[line.id],
        })),
      }),
    onError: (error, { submitted }) => {
      showFieldErrors(form, error, (field) => {
        if (field === config.date) return 'date'
        const match = /^lines\[(\d+)\]\.quantity$/.exec(field)
        return match && submitted[Number(match[1])]
          ? `quantities[${submitted[Number(match[1])].id}]`
          : field
      })
      if (errorBody(error)?.code === 'INSUFFICIENT_STOCK') void stock.refetch()
      if (errorBody(error)?.code === 'CONCURRENT_MODIFICATION') close()
    },
    onSuccess: async () => {
      await refreshBusiness(
        client,
        config.path,
        config.documentPath,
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
      width={760}
      title={`${config.document} 처리 — ${order.orderNo}`}
      onCancel={close}
      closable={!save.isPending}
      maskClosable={!save.isPending}
      keyboard={!save.isPending}
      cancelButtonProps={{ disabled: save.isPending }}
      onOk={() => form.submit()}
      okText={`${config.document} 확정`}
      cancelText="취소"
      confirmLoading={save.isPending}
      okButtonProps={{
        disabled:
          !lines.some((line) => Number(quantities?.[line.id]) > 0) ||
          (shipping && (!warehouseId || stock.isFetching || stock.isError)),
      }}
    >
      <Form
        form={form}
        layout="vertical"
        initialValues={{
          date: today(),
          quantities: Object.fromEntries(
            lines.map((line) => [line.id, shipping ? 0 : line.remainingQuantity]),
          ),
        }}
        onFinish={(values) => {
          const submitted = lines.filter((line) => Number(values.quantities[line.id]) > 0)
          if (submitted.length && !save.isPending) save.mutate({ values, submitted })
        }}
      >
        <div className="form-meta">
          <Form.Item label={`${config.document}창고`} name="warehouseId" rules={required}>
            <WarehouseSelect
              onChange={() => {
                if (shipping) form.setFieldValue('quantities', {})
              }}
            />
          </Form.Item>
          <Form.Item label={`${config.document}일`} name="date" rules={required}>
            <DatePicker format="YYYY-MM-DD" />
          </Form.Item>
        </div>
        {shipping && stock.isError && (
          <DetailState pending={false} retry={() => void stock.refetch()} />
        )}
        <Table
          rowKey="id"
          dataSource={lines}
          pagination={false}
          loading={shipping && stock.isFetching}
          columns={[
            { title: '품목', dataIndex: 'itemName' },
            { title: '잔량', dataIndex: 'remainingQuantity', align: 'right', render: number },
            ...(shipping && warehouseId
              ? [
                  {
                    title: '창고 재고',
                    key: 'stock',
                    align: 'right' as const,
                    render: (_: unknown, line: OrderLine) =>
                      stock.data ? number(stock.data.get(line.itemId) ?? 0) : '—',
                  },
                ]
              : []),
            {
              title: `${config.document}수량`,
              key: 'quantity',
              align: 'right',
              render: (_: unknown, line: OrderLine) => {
                const max = shipping
                  ? Math.min(line.remainingQuantity, stock.data?.get(line.itemId) ?? 0)
                  : line.remainingQuantity
                return (
                  <Form.Item
                    className="table-field"
                    name={['quantities', line.id]}
                    rules={[{ type: 'integer', min: 0, max }]}
                  >
                    <InputNumber
                      {...num}
                      max={max}
                      disabled={shipping && (!stock.data || stock.isFetching)}
                      aria-label={`${line.itemName} ${config.document}수량`}
                    />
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
