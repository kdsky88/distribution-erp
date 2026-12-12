import {
  AppstoreOutlined,
  ContactsOutlined,
  DatabaseOutlined,
  InboxOutlined,
  ShoppingCartOutlined,
} from '@ant-design/icons'
import { Card, Col, Empty, Row, Skeleton, Statistic, Table } from 'antd'
import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import {
  Bar,
  BarChart,
  CartesianGrid,
  Legend,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from 'recharts'
import { get } from '../../api/client'
import type { DashboardSummary } from '../../api/types'
import { Heading, LoadError, money, number } from '../../components/common'

export function DashboardPage() {
  const query = useQuery({
    queryKey: ['/dashboard/summary'],
    queryFn: ({ signal }) => get<DashboardSummary>('/dashboard/summary', undefined, signal),
  })
  return (
    <>
      <Heading title="대시보드" />
      {query.isPending && (
        <Card>
          <Skeleton active />
        </Card>
      )}
      {query.isError && <LoadError retry={() => void query.refetch()} />}
      {query.data && <Overview summary={query.data} />}
    </>
  )
}

function Overview({ summary }: { summary: DashboardSummary }) {
  const stats = [
    { label: '품목', value: summary.itemCount, icon: <AppstoreOutlined />, to: '/items' },
    { label: '거래처', value: summary.partnerCount, icon: <ContactsOutlined />, to: '/partners' },
    { label: '창고', value: summary.warehouseCount, icon: <DatabaseOutlined />, to: '/warehouses' },
    {
      label: '진행 발주',
      value: summary.openPurchaseOrders,
      icon: <InboxOutlined />,
      to: '/purchase-orders?progress=true',
    },
    {
      label: '진행 수주',
      value: summary.openSalesOrders,
      icon: <ShoppingCartOutlined />,
      to: '/sales-orders?progress=true',
    },
  ]
  return (
    <div className="dashboard">
      <div className="summary-cards">
        {stats.map(({ label, value, icon, to }) => (
          <Link to={to} key={label}>
            <Card hoverable className="stat-card">
              <div className="stat-icon">{icon}</div>
              <Statistic title={label} value={value} />
            </Card>
          </Link>
        ))}
      </div>
      <Row gutter={[16, 16]}>
        <Col span={15}>
          <Card title="월별 매입·매출" extra="최근 6개월">
            {summary.monthly.length ? (
              <div className="sales-chart" aria-label="월별 매입 및 매출 차트">
                <ResponsiveContainer width="100%" height="100%">
                  <BarChart
                    data={[...summary.monthly].sort((a, b) => a.month.localeCompare(b.month))}
                    margin={{ top: 10, right: 8, left: 12, bottom: 0 }}
                  >
                    <CartesianGrid vertical={false} stroke="#e7ecf5" />
                    <XAxis dataKey="month" axisLine={false} tickLine={false} fontSize={12} />
                    <YAxis
                      width={84}
                      axisLine={false}
                      tickLine={false}
                      fontSize={12}
                      tickFormatter={number}
                    />
                    <Tooltip
                      formatter={(value) => (typeof value === 'number' ? money(value) : '—')}
                    />
                    <Legend />
                    <Bar
                      dataKey="purchaseAmount"
                      name="매입(순)"
                      fill="#315dd0"
                      radius={[4, 4, 0, 0]}
                    />
                    <Bar
                      dataKey="salesAmount"
                      name="매출(순)"
                      fill="#149782"
                      radius={[4, 4, 0, 0]}
                    />
                  </BarChart>
                </ResponsiveContainer>
              </div>
            ) : (
              <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} />
            )}
          </Card>
        </Col>
        <Col span={9}>
          <Card title="안전재고 미달" extra={<Link to="/stocks?lowStockOnly=true">재고 현황</Link>}>
            <Table
              rowKey="itemId"
              dataSource={summary.lowStockItems}
              pagination={false}
              size="small"
              locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} /> }}
              columns={[
                {
                  title: '품목',
                  dataIndex: 'itemName',
                  render: (name: string, row) => (
                    <Link to={`/stock-ledger?itemId=${row.itemId}`}>{name}</Link>
                  ),
                },
                {
                  title: '현재 / 안전재고',
                  key: 'stock',
                  align: 'right',
                  render: (_, row) => (
                    <span className="negative">
                      {number(row.totalQuantity)} / {number(row.safetyStock)}
                    </span>
                  ),
                },
              ]}
            />
          </Card>
        </Col>
      </Row>
    </div>
  )
}
