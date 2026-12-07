import { useState } from 'react'
import { App, Button, Card, Checkbox, DatePicker, Descriptions, Empty, Form, Input, Popconfirm, Select, Space, Table } from 'antd'
import type { TableColumnsType } from 'antd'
import { PlusOutlined } from '@ant-design/icons'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router-dom'
import dayjs from 'dayjs'
import type { Dayjs } from 'dayjs'
import { api, errorBody, showFieldErrors } from '../api/client'
import { useAvailableStock } from '../api/stock'
import { documentHistory, fetchOrderPage, orderConfig, partnerName, refreshBusiness, useOrder } from '../api/orders'
import type { Order, OrderKind } from '../api/orders'
import type { DocSummary, OrderLine, OrderStatus } from '../api/types'
import { useAuth } from '../auth/AuthContext'
import { Dates, DetailState, Filters, Heading, Keyword, ListTable, money, number, options, required, statuses, StatusTag, today, useList } from '../components/common'
import { PartnerSelect } from '../components/selects'
import { OrderLinesEditor } from '../components/OrderLinesEditor'
import type { DraftLine } from '../components/OrderLinesEditor'
import { ProcessOrderModal } from '../components/ProcessOrderModal'

export function Orders({ kind }: { kind: OrderKind }) {
  const config = orderConfig[kind]
  const { user } = useAuth()
  const navigate = useNavigate()
  const canWrite = user?.role === 'ADMIN' || user?.role === config.role
  const list = useList<Order>(config.path, {
    filterKeys: ['keyword', 'status', 'progress', config.partnerId, 'from', 'to'],
    fetchPage: (params, signal) => fetchOrderPage(config.path, params, signal),
  })
  return <>
    <Heading title={`${config.label} 목록`} action={canWrite && <Button type="primary" icon={<PlusOutlined />} onClick={() => navigate(`${config.path}/new`)}>{config.label} 등록</Button>} />
    <ListTable list={list} table={{ rowKey: 'id', columns: [
      { title: `${config.label}번호`, dataIndex: 'orderNo', render: (value: string, row) => <Link to={`${config.path}/${row.id}`}>{value}</Link> },
      { title: config.partner, key: 'partner', render: (_, row) => partnerName(row) },
      { title: `${config.label}일`, dataIndex: 'orderDate' }, { title: '납기일', dataIndex: 'dueDate' },
      { title: '상태', dataIndex: 'status', render: (status: OrderStatus) => <StatusTag status={status} /> },
      { title: '합계', dataIndex: 'totalAmount', align: 'right', render: money }, { title: '작성자', dataIndex: 'createdBy' },
    ] }}>
      <Filters values={list.filters} submit={list.searchFilters}>
        <Keyword placeholder={`문서번호 또는 ${config.partner}`} />
        <Form.Item name="status"><Select className="filter-select" options={options(statuses)} placeholder="상태" allowClear /></Form.Item>
        <Form.Item name="progress" valuePropName="checked"><Checkbox>진행 중</Checkbox></Form.Item>
        <Form.Item name={config.partnerId}><PartnerSelect type={config.partnerType} active={false} allowClear /></Form.Item>
        <Dates />
      </Filters>
    </ListTable>
  </>
}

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
  if (!query.data) return <DetailState pending={query.isPending} retry={() => void query.refetch()} />
  if (query.data.status !== 'DRAFT') return <Card>
    <Heading title="초안 상태에서만 수정할 수 있습니다" action={<Link to={`${config.path}/${id}`}>상세로 돌아가기</Link>} />
  </Card>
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
        [config.partnerId]: values[config.partnerId], orderDate: values.orderDate.format('YYYY-MM-DD'),
        dueDate: values.dueDate?.format('YYYY-MM-DD'), memo: values.memo,
        lines: values.lines.map(({ itemId, quantity, unitPrice }) => ({ itemId, quantity, unitPrice })),
        ...(order && { version: order.version }),
      }
      return (order ? await api.put<Order>(backTo, body) : await api.post<Order>(config.path, body)).data
    },
    onError: (error) => showFieldErrors(form, error),
    onSuccess: async (saved) => {
      await refreshBusiness(client, config.path, '/audit-logs')
      navigate(`${config.path}/${saved.id}`, { replace: true })
    },
  })
  return <>
    <Heading title={`${config.label} ${order ? '수정' : '등록'}`} action={<Link to={backTo}>{order ? '상세로 돌아가기' : '목록으로 돌아가기'}</Link>} />
    <Card>
      <Form form={form} layout="vertical" initialValues={order ? {
        supplierId: 'supplierId' in order ? order.supplierId : undefined,
        customerId: 'customerId' in order ? order.customerId : undefined,
        orderDate: dayjs(order.orderDate), dueDate: order.dueDate ? dayjs(order.dueDate) : undefined,
        memo: order.memo, lines: order.lines,
      } : { orderDate: today(), lines: [{ quantity: 1 }] }} onFinish={(values) => {
        if (save.isPending) return
        if (new Set(values.lines.map((line) => line.itemId)).size !== values.lines.length) {
          void message.error('같은 품목을 두 번 선택할 수 없습니다.')
          return
        }
        save.mutate(values)
      }}>
        <div className="form-meta">
          <Form.Item label={config.partner} name={config.partnerId} rules={required}><PartnerSelect type={config.partnerType} /></Form.Item>
          <Form.Item label={`${config.label}일`} name="orderDate" rules={required}><DatePicker format="YYYY-MM-DD" /></Form.Item>
          <Form.Item label="납기일" name="dueDate"><DatePicker format="YYYY-MM-DD" /></Form.Item>
        </div>
        <Form.Item label="메모" name="memo"><Input.TextArea rows={2} /></Form.Item>
        <OrderLinesEditor kind={kind} form={form} />
        <div className="form-actions"><Space><Button onClick={() => navigate(backTo)} disabled={save.isPending}>취소</Button><Button type="primary" htmlType="submit" loading={save.isPending}>저장</Button></Space></div>
      </Form>
    </Card>
  </>
}

const actionLabels = { confirm: '확정', cancel: '취소', close: '잔량 마감' }

export function OrderDetail({ kind }: { kind: OrderKind }) {
  const { id } = useParams()
  const config = orderConfig[kind]
  const query = useOrder(kind, id)
  const client = useQueryClient()
  const navigate = useNavigate()
  const { user } = useAuth()
  const [processing, setProcessing] = useState(false)
  const availability = useAvailableStock(query.data?.lines.map((line) => line.itemId) ?? [], kind === 'sales' && query.data?.status === 'DRAFT')
  const action = useMutation({
    mutationFn: (value: keyof typeof actionLabels) => api.post(`${config.path}/${id}/${value}`),
    onSuccess: () => refreshBusiness(client, config.path, '/audit-logs', ...(kind === 'sales' ? ['/items', '/stocks'] : [])),
    onError: (error, value) => {
      if (kind === 'sales' && value === 'confirm' && errorBody(error)?.code === 'INSUFFICIENT_STOCK') {
        void refreshBusiness(client, config.path, '/items', '/stocks')
      }
    },
  })
  if (!query.data) return <DetailState pending={query.isPending} retry={() => void query.refetch()} />
  const order = query.data
  const history = documentHistory(order)
  const canWrite = user?.role === 'ADMIN' || user?.role === config.role
  const canProcess = (user?.role === 'ADMIN' || user?.role === 'WAREHOUSE') && (order.status === 'CONFIRMED' || order.status === 'PARTIAL')
  const draft = order.status === 'DRAFT'
  const actions: (keyof typeof actionLabels)[] = []
  if (draft) actions.push('confirm')
  if (draft || (order.status === 'CONFIRMED' && history.length === 0)) actions.push('cancel')
  if (order.status === 'PARTIAL') actions.push('close')
  const lineColumns: TableColumnsType<OrderLine> = [
    { title: '#', dataIndex: 'lineNo' },
    { title: '품목', dataIndex: 'itemName', render: (name: string, row) => `${row.itemCode} · ${name}` },
    { title: '단위', dataIndex: 'unit' },
    { title: '수량', dataIndex: 'quantity', align: 'right', render: number },
    ...(kind === 'sales' && draft ? [{ title: '가용재고', key: 'available', align: 'right' as const, render: (_: unknown, line: OrderLine) => {
      const available = availability.get(line.itemId)
      return available === undefined ? '—' : <span className={available < line.quantity ? 'negative' : undefined}>{number(available)}</span>
    } }] : []),
    { title: config.document, dataIndex: 'processedQuantity', align: 'right', render: number },
    { title: '잔량', dataIndex: 'remainingQuantity', align: 'right', render: number },
    { title: '단가', dataIndex: 'unitPrice', align: 'right', render: money },
    { title: '금액', dataIndex: 'amount', align: 'right', render: money },
  ]
  return <>
    <Heading title={`${order.orderNo}`} action={<Space wrap>
      {canWrite && draft && <Button disabled={action.isPending} onClick={() => navigate(`${config.path}/${id}/edit`)}>수정</Button>}
      {canWrite && actions.map((value) => value === 'confirm'
        ? <Button key={value} type="primary" loading={action.isPending} onClick={() => action.mutate(value)}>확정</Button>
        : <Popconfirm key={value} title={`${actionLabels[value]}하시겠습니까?`} onConfirm={() => action.mutateAsync(value).catch(() => undefined)} okText={actionLabels[value]} cancelText="닫기">
          <Button danger disabled={action.isPending}>{actionLabels[value]}</Button>
        </Popconfirm>)}
      {canProcess && <Button type="primary" disabled={action.isPending} onClick={() => setProcessing(true)}>{config.document} 처리</Button>}
      <Link to={config.path}>목록</Link>
    </Space>} />
    <div className="detail-stack">
      <Card title={`${config.label} 정보`} extra={<StatusTag status={order.status} />}>
        <Descriptions column={3} items={[
          { key: 'partner', label: config.partner, children: partnerName(order) },
          { key: 'date', label: `${config.label}일`, children: order.orderDate },
          { key: 'due', label: '납기일', children: order.dueDate ?? '—' },
          { key: 'created', label: '작성자', children: order.createdBy },
          { key: 'total', label: '합계', children: money(order.totalAmount) },
          { key: 'memo', label: '메모', children: order.memo || '—' },
        ]} />
      </Card>
      <Card title="품목 라인"><Table rowKey="id" columns={lineColumns} dataSource={order.lines} pagination={false} /></Card>
      <Card title={`${config.document} 이력`}>
        <Table<DocSummary> rowKey="id" dataSource={history} pagination={false} locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} /> }} columns={[
          { title: '전표번호', dataIndex: 'no', render: (no: string, row) => <Link to={`${config.documentPath}?record=${row.id}`}>{no}</Link> },
          { title: `${config.document}일`, dataIndex: 'date' }, { title: '창고', dataIndex: 'warehouseName' },
          { title: '수량', dataIndex: 'totalQuantity', align: 'right', render: number },
        ]} />
      </Card>
    </div>
    {processing && canProcess && <ProcessOrderModal kind={kind} order={order} close={() => setProcessing(false)} />}
  </>
}
