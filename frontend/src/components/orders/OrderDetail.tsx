import { useState } from 'react'
import { Button, Card, Descriptions, Empty, Popconfirm, Space, Table } from 'antd'
import type { TableColumnsType } from 'antd'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router-dom'
import { api, errorBody } from '../../api/client'
import { useAvailableStock } from '../../api/stock'
import {
  documentHistory,
  orderConfig,
  partnerName,
  refreshBusiness,
  useOrder,
} from '../../api/orders'
import type { OrderKind } from '../../api/orders'
import type { DocSummary, OrderLine } from '../../api/types'
import { useCan } from '../../auth/permissions'
import { DetailState, Heading, money, number, StatusTag } from '../../components/common'
import { ProcessOrderModal } from '../../components/ProcessOrderModal'

const actionLabels = { confirm: '확정', cancel: '취소', close: '잔량 마감' }

export function OrderDetail({ kind }: { kind: OrderKind }) {
  const { id } = useParams()
  const config = orderConfig[kind]
  const query = useOrder(kind, id)
  const client = useQueryClient()
  const navigate = useNavigate()
  const canWrite = useCan(config.writePermission)
  const canProcessOrder = useCan(config.processPermission)
  const [processing, setProcessing] = useState(false)
  const availability = useAvailableStock(
    query.data?.lines.map((line) => line.itemId) ?? [],
    kind === 'sales' && query.data?.status === 'DRAFT',
  )
  const action = useMutation({
    mutationFn: (value: keyof typeof actionLabels) => api.post(`${config.path}/${id}/${value}`),
    onSuccess: () =>
      refreshBusiness(
        client,
        config.path,
        '/audit-logs',
        ...(kind === 'sales' ? ['/items', '/stocks'] : []),
      ),
    onError: (error, value) => {
      if (
        kind === 'sales' &&
        value === 'confirm' &&
        errorBody(error)?.code === 'INSUFFICIENT_STOCK'
      ) {
        void refreshBusiness(client, config.path, '/items', '/stocks')
      }
    },
  })
  if (!query.data)
    return <DetailState pending={query.isPending} retry={() => void query.refetch()} />
  const order = query.data
  const history = documentHistory(order)
  const canProcess = canProcessOrder && (order.status === 'CONFIRMED' || order.status === 'PARTIAL')
  const draft = order.status === 'DRAFT'
  const actions: (keyof typeof actionLabels)[] = []
  if (draft) actions.push('confirm')
  if (draft || (order.status === 'CONFIRMED' && history.length === 0)) actions.push('cancel')
  if (order.status === 'PARTIAL') actions.push('close')
  const lineColumns: TableColumnsType<OrderLine> = [
    { title: '#', dataIndex: 'lineNo' },
    {
      title: '품목',
      dataIndex: 'itemName',
      render: (name: string, row) => `${row.itemCode} · ${name}`,
    },
    { title: '단위', dataIndex: 'unit' },
    { title: '수량', dataIndex: 'quantity', align: 'right', render: number },
    ...(kind === 'sales' && draft
      ? [
          {
            title: '가용재고',
            key: 'available',
            align: 'right' as const,
            render: (_: unknown, line: OrderLine) => {
              const available = availability.get(line.itemId)
              return available === undefined ? (
                '—'
              ) : (
                <span className={available < line.quantity ? 'negative' : undefined}>
                  {number(available)}
                </span>
              )
            },
          },
        ]
      : []),
    { title: config.document, dataIndex: 'processedQuantity', align: 'right', render: number },
    { title: '잔량', dataIndex: 'remainingQuantity', align: 'right', render: number },
    { title: '단가', dataIndex: 'unitPrice', align: 'right', render: money },
    { title: '금액', dataIndex: 'amount', align: 'right', render: money },
  ]
  return (
    <>
      <Heading
        title={`${order.orderNo}`}
        action={
          <Space wrap>
            {canWrite && draft && (
              <Button
                disabled={action.isPending}
                onClick={() => navigate(`${config.path}/${id}/edit`)}
              >
                수정
              </Button>
            )}
            {canWrite &&
              actions.map((value) =>
                value === 'confirm' ? (
                  <Button
                    key={value}
                    type="primary"
                    loading={action.isPending}
                    onClick={() => action.mutate(value)}
                  >
                    확정
                  </Button>
                ) : (
                  <Popconfirm
                    key={value}
                    title={`${actionLabels[value]}하시겠습니까?`}
                    onConfirm={() => action.mutateAsync(value).catch(() => undefined)}
                    okText={actionLabels[value]}
                    cancelText="닫기"
                  >
                    <Button danger disabled={action.isPending}>
                      {actionLabels[value]}
                    </Button>
                  </Popconfirm>
                ),
              )}
            {canProcess && (
              <Button
                type="primary"
                disabled={action.isPending}
                onClick={() => setProcessing(true)}
              >
                {config.document} 처리
              </Button>
            )}
            <Link to={config.path}>목록</Link>
          </Space>
        }
      />
      <div className="detail-stack">
        <Card title={`${config.label} 정보`} extra={<StatusTag status={order.status} />}>
          <Descriptions
            column={3}
            items={[
              { key: 'partner', label: config.partner, children: partnerName(order) },
              { key: 'date', label: `${config.label}일`, children: order.orderDate },
              { key: 'due', label: '납기일', children: order.dueDate ?? '—' },
              { key: 'created', label: '작성자', children: order.createdBy },
              { key: 'total', label: '합계', children: money(order.totalAmount) },
              { key: 'memo', label: '메모', children: order.memo || '—' },
            ]}
          />
        </Card>
        <Card title="품목 라인">
          <Table rowKey="id" columns={lineColumns} dataSource={order.lines} pagination={false} />
        </Card>
        <Card title={`${config.document} 이력`}>
          <Table<DocSummary>
            rowKey="id"
            dataSource={history}
            pagination={false}
            locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} /> }}
            columns={[
              {
                title: '전표번호',
                dataIndex: 'no',
                render: (no: string, row) => (
                  <Link to={`${config.documentPath}?record=${row.id}`}>{no}</Link>
                ),
              },
              { title: `${config.document}일`, dataIndex: 'date' },
              { title: '창고', dataIndex: 'warehouseName' },
              { title: '수량', dataIndex: 'totalQuantity', align: 'right', render: number },
            ]}
          />
        </Card>
      </div>
      {processing && canProcess && (
        <ProcessOrderModal kind={kind} order={order} close={() => setProcessing(false)} />
      )}
    </>
  )
}
