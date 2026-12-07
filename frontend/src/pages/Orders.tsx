import { useState } from 'react'
import { Button, Card, DatePicker, Descriptions, Empty, Form, InputNumber, Popconfirm, Select, Space, Spin, Table, Tag } from 'antd'
import type { TableColumnsType } from 'antd'
import { DeleteOutlined, PlusOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router-dom'
import dayjs from 'dayjs'
import type { Dayjs } from 'dayjs'
import { api, get } from '../api/client'
import type { Order, OrderLine, OrderRequest, OrderStatus } from '../api/types'
import { currency, PartnerSelect, dateTime, Heading, ItemSelect, LoadError, options, Search, statusColors, statusLabels, usePage } from './shared'

function orderBadge(status: OrderStatus) {
  return <Tag color={statusColors[status]}>{statusLabels[status]}</Tag>
}

const orderColumns: TableColumnsType<Order> = [
  { title: '주문번호', dataIndex: 'orderNo', render: (value: string, row) => <Link to={`/orders/${row.id}`}>{value}</Link> },
  { title: '거래처', dataIndex: 'partnerName' },
  { title: '주문일', dataIndex: 'orderDate' },
  { title: '상태', dataIndex: 'status', render: orderBadge },
  { title: '합계', dataIndex: 'totalAmount', align: 'right', render: currency },
]

export function Orders() {
  const navigate = useNavigate()
  const [keyword, setKeyword] = useState('')
  const [status, setStatus] = useState<OrderStatus>()
  const { query, resetPage, pagination } = usePage<Order>('orders', { status, keyword })

  return <>
    <Heading title="판매 주문" action={<Button type="primary" icon={<PlusOutlined />} onClick={() => navigate('/orders/new')}>주문 생성</Button>} />
    <Card>
      <Space wrap className="filters">
        <Search placeholder="주문번호 또는 거래처 검색" onSearch={(value) => { setKeyword(value); resetPage() }} />
        <Select<OrderStatus> className="filter-select" placeholder="주문 상태" allowClear options={options(statusLabels)} value={status}
          onChange={(value) => { setStatus(value); resetPage() }} />
      </Space>
      {query.isError ? <LoadError retry={() => void query.refetch()} /> :
        <Table rowKey="id" columns={orderColumns} dataSource={query.data?.content} loading={query.isFetching} pagination={pagination} scroll={{ x: 'max-content' }} />}
    </Card>
  </>
}

type OrderFormValues = Omit<OrderRequest, 'orderDate'> & { orderDate: Dayjs }
const amount = (line?: Partial<OrderRequest['lines'][number]>) => (line?.quantity ?? 0) * (line?.unitPrice ?? 0)

export function CreateOrder() {
  const [form] = Form.useForm<OrderFormValues>()
  const lines = Form.useWatch('lines', form) ?? []
  const navigate = useNavigate()
  const client = useQueryClient()
  const save = useMutation({
    mutationFn: async (values: OrderFormValues) => (await api.post<Order>('/orders', {
      ...values, orderDate: values.orderDate.format('YYYY-MM-DD'),
    })).data,
    onSuccess: (order) => {
      void client.invalidateQueries({ queryKey: ['orders'] })
      void client.invalidateQueries({ queryKey: ['dashboard'] })
      navigate(`/orders/${order.id}`, { replace: true })
    },
  })

  return <>
    <Heading title="주문 생성" action={<Link to="/orders">주문 목록</Link>} />
    <Card>
      <Form<OrderFormValues> form={form} layout="vertical" initialValues={{ orderDate: dayjs(), lines: [{ quantity: 1 }] }}
        onFinish={(values) => { if (!save.isPending) save.mutate(values) }}>
        <div className="order-meta">
          <Form.Item label="거래처" name="partnerId" rules={[{ required: true }]}><PartnerSelect /></Form.Item>
          <Form.Item label="주문일" name="orderDate" rules={[{ required: true }]}><DatePicker format="YYYY-MM-DD" /></Form.Item>
        </div>
        <h2>주문 품목</h2>
        <Form.List name="lines" rules={[{ validator: (_, value) => value?.length ? Promise.resolve() : Promise.reject(new Error('품목을 1개 이상 추가하세요.')) }]}>
          {(fields, { add, remove }, { errors }) => <>
            {fields.map(({ key, name, ...field }) => (
              <div className="order-line" key={key}>
                <Form.Item {...field} label="품목" name={[name, 'itemId']} rules={[{ required: true }]}>
                  <ItemSelect onChange={(_, item) => { if (item) form.setFieldValue(['lines', name, 'unitPrice'], item.unitPrice) }} />
                </Form.Item>
                <Form.Item {...field} label="수량" name={[name, 'quantity']} rules={[
                  { required: true },
                  { validator: (_, value: number | undefined) => value == null || value > 0 ? Promise.resolve() : Promise.reject(new Error('0보다 큰 수량을 입력하세요.')) },
                ]}><InputNumber precision={0} /></Form.Item>
                <Form.Item {...field} label="단가 (원)" name={[name, 'unitPrice']} rules={[{ required: true }]}><InputNumber min={0} precision={0} /></Form.Item>
                <div className="line-amount"><span>금액</span><strong>{currency(amount(lines[name]))}</strong></div>
                <Button className="remove-line" aria-label={`${name + 1}번째 품목 삭제`} danger type="text" icon={<DeleteOutlined />} onClick={() => remove(name)} />
              </div>
            ))}
            <Form.ErrorList errors={errors} />
            <Button type="dashed" icon={<PlusOutlined />} onClick={() => add({ quantity: 1 })}>품목 추가</Button>
          </>}
        </Form.List>
        <div className="order-total">
          <div>합계 <strong>{currency(lines.reduce((total, line) => total + amount(line), 0))}</strong></div>
          <Button type="primary" htmlType="submit" loading={save.isPending}>주문 저장</Button>
        </div>
      </Form>
    </Card>
  </>
}

const lineColumns: TableColumnsType<OrderLine> = [
  { title: '품목명', dataIndex: 'itemName' },
  { title: '수량', dataIndex: 'quantity', align: 'right' },
  { title: '단가', dataIndex: 'unitPrice', align: 'right', render: currency },
  { title: '금액', dataIndex: 'amount', align: 'right', render: currency },
]
const actionsByStatus = {
  DRAFT: ['confirm', 'cancel'],
  CONFIRMED: ['ship', 'cancel'],
  SHIPPED: [],
  CANCELLED: [],
} as const
const actionLabels = { confirm: '확정', ship: '출고', cancel: '취소' }

export function OrderDetail() {
  const { id } = useParams()
  const client = useQueryClient()
  const query = useQuery({ queryKey: ['orders', 'detail', id], queryFn: ({ signal }) => get<Order>(`/orders/${id}`, undefined, signal) })
  const transition = useMutation({
    mutationFn: (action: keyof typeof actionLabels) => api.post(`/orders/${id}/${action}`),
    onSuccess: async (_, action) => {
      const refresh = [client.invalidateQueries({ queryKey: ['orders'] }), client.invalidateQueries({ queryKey: ['dashboard'] })]
      if (action === 'ship') refresh.push(client.invalidateQueries({ queryKey: ['items'] }), client.invalidateQueries({ queryKey: ['stock/movements'] }))
      await Promise.all(refresh)
    },
  })
  if (query.isPending) return <div className="center"><Spin /></div>
  if (query.isError) return <LoadError retry={() => void query.refetch()} />

  const order = query.data
  return <>
    <Heading title={order.orderNo} action={<Link to="/orders">주문 목록</Link>} />
    <div className="detail-stack">
      <Card title="주문 정보" extra={orderBadge(order.status)}>
        <Descriptions column={{ xs: 1, sm: 2, lg: 4 }} items={[
          { key: 'partner', label: '거래처', children: order.partnerName },
          { key: 'date', label: '주문일', children: order.orderDate },
          { key: 'created', label: '등록 일시', children: dateTime(order.createdAt) },
          { key: 'total', label: '합계', children: currency(order.totalAmount) },
        ]} />
        <Space wrap>
          {actionsByStatus[order.status].map((action) => <Popconfirm key={action} title={`주문을 ${actionLabels[action]}하시겠습니까?`}
            okText={actionLabels[action]} cancelText="닫기" onConfirm={() => transition.mutateAsync(action).catch(() => undefined)}>
            <Button type={action === 'cancel' ? 'default' : 'primary'} danger={action === 'cancel'} disabled={transition.isPending}>{actionLabels[action]}</Button>
          </Popconfirm>)}
        </Space>
      </Card>
      <Card title="주문 품목">
        {order.lines.length ? <Table rowKey="id" dataSource={order.lines} columns={lineColumns} pagination={false} scroll={{ x: 'max-content' }} /> :
          <Empty description="등록된 품목이 없습니다" />}
      </Card>
    </div>
  </>
}
