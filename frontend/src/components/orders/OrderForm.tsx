import { App, Button, Card, DatePicker, Form, Input, Space } from 'antd'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router-dom'
import dayjs from 'dayjs'
import type { Dayjs } from 'dayjs'
import { api, showFieldErrors } from '../../api/client'
import { orderConfig, refreshBusiness, useOrder } from '../../api/orders'
import type { Order, OrderKind } from '../../api/orders'
import { DetailState, Heading, required, today } from '../../components/common'
import { PartnerSelect } from '../../components/selects'
import { OrderLinesEditor } from '../../components/OrderLinesEditor'
import type { DraftLine } from '../../components/OrderLinesEditor'

type OrderFormValues = {
  supplierId?: number
  customerId?: number
  orderDate: Dayjs
  dueDate?: Dayjs
  memo?: string
  lines: DraftLine[]
}

export function OrderForm({ kind }: { kind: OrderKind }) {
  const { id } = useParams()
  const query = useOrder(kind, id)
  const config = orderConfig[kind]
  if (!id) return <OrderEditor kind={kind} />
  if (!query.data)
    return <DetailState pending={query.isPending} retry={() => void query.refetch()} />
  if (query.data.status !== 'DRAFT')
    return (
      <Card>
        <Heading
          title="초안 상태에서만 수정할 수 있습니다"
          action={<Link to={`${config.path}/${id}`}>상세로 돌아가기</Link>}
        />
      </Card>
    )
  return <OrderEditor key={`${id}:${query.data.version}`} kind={kind} order={query.data} />
}

function OrderEditor({ kind, order }: { kind: OrderKind; order?: Order }) {
  const config = orderConfig[kind]
  const [form] = Form.useForm<OrderFormValues>()
  const navigate = useNavigate()
  const client = useQueryClient()
  const { message } = App.useApp()
  const backTo = order ? `${config.path}/${order.id}` : config.path
  const save = useMutation({
    mutationFn: async (values: OrderFormValues) => {
      const body = {
        [config.partnerId]: values[config.partnerId],
        orderDate: values.orderDate.format('YYYY-MM-DD'),
        dueDate: values.dueDate?.format('YYYY-MM-DD'),
        memo: values.memo,
        lines: values.lines.map(({ itemId, quantity, unitPrice }) => ({
          itemId,
          quantity,
          unitPrice,
        })),
        ...(order && { version: order.version }),
      }
      return (order ? await api.put<Order>(backTo, body) : await api.post<Order>(config.path, body))
        .data
    },
    onError: (error) => showFieldErrors(form, error),
    onSuccess: async (saved) => {
      await refreshBusiness(client, config.path, '/audit-logs')
      navigate(`${config.path}/${saved.id}`, { replace: true })
    },
  })
  return (
    <>
      <Heading
        title={`${config.label} ${order ? '수정' : '등록'}`}
        action={<Link to={backTo}>{order ? '상세로 돌아가기' : '목록으로 돌아가기'}</Link>}
      />
      <Card>
        <Form
          form={form}
          layout="vertical"
          initialValues={
            order
              ? {
                  supplierId: 'supplierId' in order ? order.supplierId : undefined,
                  customerId: 'customerId' in order ? order.customerId : undefined,
                  orderDate: dayjs(order.orderDate),
                  dueDate: order.dueDate ? dayjs(order.dueDate) : undefined,
                  memo: order.memo,
                  lines: order.lines,
                }
              : { orderDate: today(), lines: [{ quantity: 1 }] }
          }
          onFinish={(values) => {
            if (save.isPending) return
            if (new Set(values.lines.map((line) => line.itemId)).size !== values.lines.length) {
              void message.error('같은 품목을 두 번 선택할 수 없습니다.')
              return
            }
            save.mutate(values)
          }}
        >
          <div className="form-meta">
            <Form.Item label={config.partner} name={config.partnerId} rules={required}>
              <PartnerSelect type={config.partnerType} />
            </Form.Item>
            <Form.Item label={`${config.label}일`} name="orderDate" rules={required}>
              <DatePicker format="YYYY-MM-DD" />
            </Form.Item>
            <Form.Item label="납기일" name="dueDate">
              <DatePicker format="YYYY-MM-DD" />
            </Form.Item>
          </div>
          <Form.Item label="메모" name="memo">
            <Input.TextArea rows={2} />
          </Form.Item>
          <OrderLinesEditor kind={kind} form={form} />
          <div className="form-actions">
            <Space>
              <Button onClick={() => navigate(backTo)} disabled={save.isPending}>
                취소
              </Button>
              <Button type="primary" htmlType="submit" loading={save.isPending}>
                저장
              </Button>
            </Space>
          </div>
        </Form>
      </Card>
    </>
  )
}
