import { useEffect, useState } from 'react'
import { Breadcrumb, Button, Layout, Menu, Space, Tag, Typography } from 'antd'
import {
  AppstoreOutlined,
  BarChartOutlined,
  DatabaseOutlined,
  InboxOutlined,
  LogoutOutlined,
  SettingOutlined,
  ShoppingCartOutlined,
} from '@ant-design/icons'
import { Link, Outlet, useLocation } from 'react-router-dom'
import { apiErrors } from '../api/client'
import { useAuth } from '../auth/AuthContext'
import { Forbidden } from '../auth/RequireRole'
import { can } from '../auth/permissions'
import { roles } from '../components/common'

const groups = [
  {
    key: 'masters',
    label: '기준정보',
    icon: <AppstoreOutlined />,
    links: [
      ['/items', '품목', 'item.read'],
      ['/partners', '거래처', 'partner.read'],
      ['/warehouses', '창고', 'warehouse.read'],
    ],
  },
  {
    key: 'purchase',
    label: '구매',
    icon: <InboxOutlined />,
    links: [
      ['/purchase-orders', '발주 목록', 'purchaseOrder.read'],
      ['/goods-receipts', '입고 내역', 'receipt.read'],
      ['/purchase-returns', '구매 반품', 'purchaseReturn.read'],
    ],
  },
  {
    key: 'sales',
    label: '판매',
    icon: <ShoppingCartOutlined />,
    links: [
      ['/sales-orders', '수주 목록', 'salesOrder.read'],
      ['/shipments', '출고 내역', 'shipment.read'],
      ['/sales-returns', '판매 반품', 'salesReturn.read'],
    ],
  },
  {
    key: 'inventory',
    label: '재고',
    icon: <DatabaseOutlined />,
    links: [
      ['/stocks', '재고 현황', 'stock.read'],
      ['/stock-ledger', '수불 이력', 'stockLedger.read'],
      ['/stock-transfers', '창고 이동', 'stockTransfer.read'],
      ['/stock-adjustments', '재고 조정', 'stockAdjustment.read'],
    ],
  },
  {
    key: 'system',
    label: '시스템',
    icon: <SettingOutlined />,
    links: [
      ['/users', '사용자', 'user.read'],
      ['/audit-logs', '감사 로그', 'auditLog.read'],
    ],
  },
] as const

export function Shell() {
  const { user, logout } = useAuth()
  const { pathname, key } = useLocation()
  const [forbiddenKey, setForbiddenKey] = useState<string>()
  const section = '/' + (pathname.split('/')[1] ?? '')
  const group = groups.find((entry) => entry.links.some(([path]) => path === section))
  const label = group?.links.find(([path]) => path === section)?.[1]
  useEffect(() => {
    const receive = (event: Event) => {
      const detail = (event as CustomEvent<{ status?: number }>).detail
      if (detail.status === 403) setForbiddenKey(key)
    }
    apiErrors.addEventListener('error', receive)
    return () => apiErrors.removeEventListener('error', receive)
  }, [key])

  if (!user) return null
  const items = [
    ...(can(user, 'dashboard.read')
      ? [{ key: '/', icon: <BarChartOutlined />, label: <Link to="/">대시보드</Link> }]
      : []),
    ...groups.flatMap(({ key, icon, label, links }) => {
      const children = links
        .filter(([, , permission]) => can(user, permission))
        .map(([path, title]) => ({ key: path, label: <Link to={path}>{title}</Link> }))
      return children.length ? [{ key, icon, label, children }] : []
    }),
  ]
  return (
    <Layout className="shell">
      <Layout.Sider width={218}>
        <Link className="brand" to="/">
          <DatabaseOutlined />
          <span>유통 ERP</span>
        </Link>
        <Menu
          theme="dark"
          mode="inline"
          selectedKeys={[section]}
          defaultOpenKeys={groups.map((entry) => entry.key)}
          items={items}
        />
      </Layout.Sider>
      <Layout>
        <Layout.Header className="topbar">
          <Space>
            <Typography.Text strong>{user.name}</Typography.Text>
            <Tag bordered={false} color="blue">
              {roles[user.role]}
            </Tag>
            <Button type="text" icon={<LogoutOutlined />} onClick={logout}>
              로그아웃
            </Button>
          </Space>
        </Layout.Header>
        <Layout.Content className="workspace">
          {group && (
            <Breadcrumb
              className="breadcrumb"
              items={[{ title: group.label }, { title: <Link to={section}>{label}</Link> }]}
            />
          )}
          {forbiddenKey === key ? <Forbidden /> : <Outlet />}
        </Layout.Content>
      </Layout>
    </Layout>
  )
}
