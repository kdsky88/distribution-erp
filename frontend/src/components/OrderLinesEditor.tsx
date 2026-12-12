import { Button, Form, Input, InputNumber } from 'antd'
import type { FormInstance } from 'antd'
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons'
import { useAvailableStock } from '../api/stock'
import type { OrderKind } from '../api/orders'
import { ItemSelect } from './selects'
import { money, num, number, required } from './common'

export type DraftLine = { itemId?: number; unit?: string; quantity?: number; unitPrice?: number }
export const lineAmount = (line?: DraftLine) => (line?.quantity ?? 0) * (line?.unitPrice ?? 0)

export function OrderLinesEditor({ kind, form }: { kind: OrderKind; form: FormInstance }) {
  const lines: DraftLine[] = Form.useWatch('lines', form) ?? []
  const availability = useAvailableStock(
    lines.map((line) => line?.itemId),
    kind === 'sales',
  )
  return (
    <Form.List
      name="lines"
      rules={[
        {
          validator: (_, value: DraftLine[] | undefined) =>
            value?.length
              ? Promise.resolve()
              : Promise.reject(new Error('품목을 1개 이상 추가하세요.')),
        },
      ]}
    >
      {(fields, { add, remove }, { errors }) => (
        <>
          <div className="heading section-heading">
            <h2>품목 라인</h2>
            <Button type="dashed" icon={<PlusOutlined />} onClick={() => add({ quantity: 1 })}>
              라인 추가
            </Button>
          </div>
          {fields.map(({ key, name }) => {
            const line = lines[name]
            const available = line?.itemId === undefined ? undefined : availability.get(line.itemId)
            const short = available !== undefined && (line?.quantity ?? 0) > available
            return (
              <div className="order-line" key={key}>
                <div className="line-amount">
                  <span>번호</span>
                  <strong>{name + 1}</strong>
                </div>
                <Form.Item label="품목" name={[name, 'itemId']} rules={required}>
                  <ItemSelect
                    exclude={lines.flatMap((line, index) =>
                      index !== name && line?.itemId !== undefined ? [line.itemId] : [],
                    )}
                    onChange={(_, item) => {
                      if (!item) return
                      form.setFieldValue(['lines', name, 'unit'], item.unit)
                      form.setFieldValue(
                        ['lines', name, 'unitPrice'],
                        kind === 'purchase' ? item.purchasePrice : item.salesPrice,
                      )
                    }}
                  />
                </Form.Item>
                <Form.Item name={[name, 'unit']} hidden>
                  <Input />
                </Form.Item>
                <div className="line-amount">
                  <span>단위</span>
                  <strong>{lines[name]?.unit ?? '—'}</strong>
                </div>
                <Form.Item
                  label="수량"
                  name={[name, 'quantity']}
                  rules={required}
                  extra={
                    available === undefined ? undefined : (
                      <span className={short ? 'negative' : undefined}>
                        가용 {number(available)}
                        {short && ' · 저장 가능, 확정 불가'}
                      </span>
                    )
                  }
                >
                  <InputNumber {...num} min={1} />
                </Form.Item>
                <Form.Item label="단가 (원)" name={[name, 'unitPrice']} rules={required}>
                  <InputNumber {...num} />
                </Form.Item>
                <div className="line-amount numeric">
                  <span>금액</span>
                  <strong>{money(lineAmount(lines[name]))}</strong>
                </div>
                <Button
                  className="remove-line"
                  aria-label={`${name + 1}번째 품목 삭제`}
                  danger
                  type="text"
                  icon={<DeleteOutlined />}
                  onClick={() => remove(name)}
                />
              </div>
            )
          })}
          <Form.ErrorList errors={errors} />
          <div className="order-total">
            합계 <strong>{money(lines.reduce((sum, line) => sum + lineAmount(line), 0))}</strong>
          </div>
        </>
      )}
    </Form.List>
  )
}
