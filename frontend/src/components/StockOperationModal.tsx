import { Button, DatePicker, Form, Input, InputNumber, Modal } from 'antd'
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import type { Dayjs } from 'dayjs'
import { api, errorBody, showFieldErrors } from '../api/client'
import { refreshBusiness } from '../api/orders'
import { useWarehouseStock } from '../api/stock'
import { ItemSelect, WarehouseSelect } from './selects'
import { DetailState, num, number, required, requiredText, Signed, today } from './common'

type StockLine = { itemId: number; quantity?: number; countedQuantity?: number }
type StockForm = {
  fromWarehouseId?: number
  toWarehouseId?: number
  transferDate?: Dayjs
  memo?: string
  warehouseId?: number
  reason?: string
  lines: StockLine[]
}

export function StockOperationModal({ transfer, close }: { transfer: boolean; close: () => void }) {
  const path = transfer ? '/stock-transfers' : '/stock-adjustments'
  const name = transfer ? '창고 이동' : '재고 조정'
  const [form] = Form.useForm<StockForm>()
  const fromWarehouse = Form.useWatch('fromWarehouseId', form)
  const toWarehouse = Form.useWatch('toWarehouseId', form)
  const warehouse = Form.useWatch('warehouseId', form)
  const lines = Form.useWatch('lines', form) ?? []
  const warehouseId = transfer ? fromWarehouse : warehouse
  const stock = useWarehouseStock(warehouseId)
  const client = useQueryClient()
  const save = useMutation({
    mutationFn: (values: StockForm) =>
      api.post(
        path,
        transfer
          ? {
              fromWarehouseId: values.fromWarehouseId,
              toWarehouseId: values.toWarehouseId,
              transferDate: values.transferDate?.format('YYYY-MM-DD'),
              memo: values.memo,
              lines: values.lines.map(({ itemId, quantity }) => ({ itemId, quantity })),
            }
          : {
              warehouseId: values.warehouseId,
              reason: values.reason,
              lines: values.lines.map(({ itemId, countedQuantity }) => ({
                itemId,
                countedQuantity,
              })),
            },
      ),
    onError: (error) => {
      showFieldErrors(form, error)
      if (errorBody(error)?.code === 'INSUFFICIENT_STOCK') void stock.refetch()
    },
    onSuccess: async () => {
      await refreshBusiness(client, path, '/stocks', '/stock-ledger', '/items', '/audit-logs')
      close()
    },
  })
  return (
    <Modal
      open
      width={840}
      title={`${name} 등록`}
      onCancel={close}
      closable={!save.isPending}
      maskClosable={!save.isPending}
      keyboard={!save.isPending}
      cancelButtonProps={{ disabled: save.isPending }}
      okText="저장"
      cancelText="취소"
      confirmLoading={save.isPending}
      okButtonProps={{ disabled: !stock.data || stock.isFetching || stock.isError }}
      onOk={() => form.submit()}
    >
      <Form
        form={form}
        layout="vertical"
        initialValues={{ transferDate: today(), lines: [{}] }}
        onFinish={(values) => {
          if (!save.isPending) save.mutate(values)
        }}
      >
        {transfer ? (
          <>
            <div className="form-meta">
              <Form.Item label="출발창고" name="fromWarehouseId" rules={required}>
                <WarehouseSelect exclude={toWarehouse ? [toWarehouse] : []} />
              </Form.Item>
              <Form.Item label="도착창고" name="toWarehouseId" rules={required}>
                <WarehouseSelect exclude={fromWarehouse ? [fromWarehouse] : []} />
              </Form.Item>
              <Form.Item label="이동일" name="transferDate" rules={required}>
                <DatePicker format="YYYY-MM-DD" />
              </Form.Item>
            </div>
            <Form.Item label="메모" name="memo">
              <Input />
            </Form.Item>
          </>
        ) : (
          <>
            <Form.Item label="창고" name="warehouseId" rules={required}>
              <WarehouseSelect />
            </Form.Item>
            <Form.Item label="사유" name="reason" rules={requiredText}>
              <Input.TextArea rows={2} />
            </Form.Item>
          </>
        )}
        {stock.isError && <DetailState pending={false} retry={() => void stock.refetch()} />}
        <Form.List
          name="lines"
          rules={[
            {
              validator: (_, values: StockLine[]) =>
                values.length
                  ? Promise.resolve()
                  : Promise.reject(new Error('품목을 1개 이상 추가하세요.')),
            },
          ]}
        >
          {(fields, { add, remove }, { errors }) => (
            <>
              {fields.map(({ key, name: index }) => {
                const item = lines[index]?.itemId
                const current =
                  item !== undefined && stock.data ? (stock.data.get(item) ?? 0) : undefined
                const counted = lines[index]?.countedQuantity
                return (
                  <div className="stock-line" key={key}>
                    <Form.Item label="품목" name={[index, 'itemId']} rules={required}>
                      <ItemSelect
                        disabled={!warehouseId}
                        exclude={lines.flatMap((line: StockLine, position: number) =>
                          position !== index && line?.itemId ? [line.itemId] : [],
                        )}
                      />
                    </Form.Item>
                    <div className="line-amount numeric">
                      <span>{transfer ? '출발창고 재고' : '현재 재고'}</span>
                      <strong>{current === undefined ? '—' : number(current)}</strong>
                    </div>
                    <Form.Item
                      label={transfer ? '이동 수량' : '실사 수량'}
                      name={[index, transfer ? 'quantity' : 'countedQuantity']}
                      dependencies={[
                        ['lines', index, 'itemId'],
                        transfer ? 'fromWarehouseId' : 'warehouseId',
                      ]}
                      rules={[
                        ...required,
                        {
                          validator: (_, value: number | undefined) => {
                            if (
                              current === undefined ||
                              value == null ||
                              (transfer ? value > 0 && value <= current : value !== current)
                            )
                              return Promise.resolve()
                            return Promise.reject(
                              new Error(
                                transfer
                                  ? '출발창고 재고 이내의 양수를 입력하세요.'
                                  : '현재 재고와 다른 수량을 입력하세요.',
                              ),
                            )
                          },
                        },
                      ]}
                    >
                      <InputNumber
                        {...num}
                        min={transfer ? 1 : 0}
                        max={transfer && current ? current : undefined}
                        disabled={current === undefined}
                      />
                    </Form.Item>
                    {!transfer && (
                      <div className="line-amount numeric">
                        <span>차이</span>
                        <strong>
                          {current === undefined || counted == null ? (
                            '—'
                          ) : (
                            <Signed value={counted - current} />
                          )}
                        </strong>
                      </div>
                    )}
                    <Button
                      className="remove-line"
                      type="text"
                      danger
                      icon={<DeleteOutlined />}
                      aria-label={`${index + 1}번째 품목 삭제`}
                      onClick={() => remove(index)}
                    />
                  </div>
                )
              })}
              <Form.ErrorList errors={errors} />
              <Button type="dashed" icon={<PlusOutlined />} onClick={() => add({})}>
                라인 추가
              </Button>
            </>
          )}
        </Form.List>
      </Form>
    </Modal>
  )
}
