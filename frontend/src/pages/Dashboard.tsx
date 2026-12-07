import { AppstoreOutlined, ContactsOutlined, ShoppingCartOutlined, WarningOutlined } from '@ant-design/icons'
import { Card, Col, Empty, Row, Spin, Statistic, Table, Tag } from 'antd'
import { useQuery } from '@tanstack/react-query'
import { Bar, BarChart, CartesianGrid, ResponsiveContainer, Tooltip, XAxis, YAxis } from 'recharts'
import { get } from '../api/client'
import type { DashboardSummary, OrderStatus } from '../api/types'
import { currency, Heading, LoadError, statusColors, statusLabels } from './shared'

export function Dashboard() {
  const query = useQuery({
    queryKey: ['dashboard'],
    queryFn: ({ signal }) => get<DashboardSummary>('/dashboard/summary', undefined, signal),
  })

  return <>
    <Heading title="대시보드" />
    {query.isPending && <div className="center"><Spin size="large" /></div>}
    {query.isError && <LoadError retry={() => void query.refetch()} />}
    {query.data && <Overview summary={query.data} />}
  </>
}

function Overview({ summary }: { summary: DashboardSummary }) {
  const statuses = Object.keys(statusLabels) as OrderStatus[]
  const orderCount = statuses.reduce((total, status) => total + summary.orderStatusCounts[status], 0)
  const stats = [
    { label: '등록 품목', value: summary.itemCount, icon: <AppstoreOutlined /> },
    { label: '거래처', value: summary.partnerCount, icon: <ContactsOutlined /> },
    { label: '전체 주문', value: orderCount, icon: <ShoppingCartOutlined /> },
    { label: '안전재고 미달', value: summary.lowStockItems.length, icon: <WarningOutlined /> },
  ]

  return <div className="dashboard">
    <Row gutter={[16, 16]}>
      {stats.map(({ label, value, icon }) => <Col xs={12} lg={6} key={label}>
        <Card className="stat-card">
          <div className="stat-icon">{icon}</div>
          <Statistic title={label} value={value} />
        </Card>
      </Col>)}
    </Row>
    <Row gutter={[16, 16]}>
      <Col xs={24} xl={16}>
        <Card title="월별 매출" extra="최근 6개월 · 출고 완료 기준">
          {summary.monthlySales.length ? <div className="sales-chart" aria-label="월별 매출 차트">
            <ResponsiveContainer width="100%" height="100%">
              <BarChart data={[...summary.monthlySales].sort((a, b) => a.month.localeCompare(b.month))} margin={{ top: 10, right: 8, left: 12, bottom: 0 }}>
                <CartesianGrid vertical={false} stroke="#e7ecf5" />
                <XAxis dataKey="month" axisLine={false} tickLine={false} fontSize={12} />
                <YAxis width={84} axisLine={false} tickLine={false} fontSize={12} tickFormatter={(value: number) => value.toLocaleString('ko-KR')} />
                <Tooltip formatter={(value) => [typeof value === 'number' ? currency(value) : '—', '매출']} />
                <Bar dataKey="amount" fill="#315dd0" barSize={36} radius={[5, 5, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </div> : <Empty description="월별 매출이 없습니다" />}
        </Card>
      </Col>
      <Col xs={24} xl={8}>
        <Card title="주문 상태 분포" className="status-card">
          {statuses.map((status) => {
            const count = summary.orderStatusCounts[status]
            const percentage = orderCount ? Math.round(count / orderCount * 100) : 0
            return <div className="status-row" key={status}>
              <div><Tag color={statusColors[status]}>{statusLabels[status]}</Tag><strong>{count.toLocaleString('ko-KR')}건 · {percentage}%</strong></div>
              <progress aria-label={statusLabels[status]} value={count} max={orderCount || 1} />
            </div>
          })}
        </Card>
      </Col>
    </Row>
    <Card title="안전재고 미달 품목">
      <Table rowKey="id" dataSource={summary.lowStockItems} pagination={summary.lowStockItems.length > 10 ? { pageSize: 10, showSizeChanger: false } : false}
        locale={{ emptyText: '안전재고 미달 품목이 없습니다' }} scroll={{ x: 'max-content' }} columns={[
          { title: '코드', dataIndex: 'code' },
          { title: '품목명', dataIndex: 'name' },
          { title: '단위', dataIndex: 'unit' },
          { title: '현재고', dataIndex: 'currentStock', align: 'right' },
          { title: '안전재고', dataIndex: 'safetyStock', align: 'right' },
          { title: '부족 수량', key: 'shortage', align: 'right', render: (_, item) => <Tag color="orange">{item.safetyStock - item.currentStock}</Tag> },
        ]} />
    </Card>
  </div>
}
