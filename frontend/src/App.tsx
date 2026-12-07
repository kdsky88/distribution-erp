import { useEffect, useState } from 'react'
import { App as AntApp, Breadcrumb, Button, Card, Divider, Form, Input, Layout, Menu, Result, Space, Tag, Typography } from 'antd'
import { AppstoreOutlined, BarChartOutlined, DatabaseOutlined, InboxOutlined, LogoutOutlined, SettingOutlined, ShoppingCartOutlined } from '@ant-design/icons'
import { useMutation } from '@tanstack/react-query'
import { Link, Navigate, Outlet, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { api, apiErrors, showFieldErrors } from './api/client'
import { AuthProvider, Forbidden, RequireRole, useAuth } from './auth/AuthContext'
import type { LoginResponse } from './auth/AuthContext'
import { roles } from './components/common'
import { Dashboard } from './pages/Dashboard'
import { MasterPage } from './pages/Masters'
import { OrderDetail, OrderForm, Orders } from './pages/Orders'
import { Documents } from './pages/Documents'
import { Ledger, Stocks } from './pages/Inventory'
import { Returns } from './pages/Returns'
import { Audit } from './pages/Audit'

const groups = [
  { key: 'masters', label: '기준정보', icon: <AppstoreOutlined />, links: [['/items', '품목'], ['/partners', '거래처'], ['/warehouses', '창고']] },
  { key: 'purchase', label: '구매', icon: <InboxOutlined />, links: [['/purchase-orders', '발주 목록'], ['/goods-receipts', '입고 내역'], ['/purchase-returns', '구매 반품']] },
  { key: 'sales', label: '판매', icon: <ShoppingCartOutlined />, links: [['/sales-orders', '수주 목록'], ['/shipments', '출고 내역'], ['/sales-returns', '판매 반품']] },
  { key: 'inventory', label: '재고', icon: <DatabaseOutlined />, links: [['/stocks', '재고 현황'], ['/stock-ledger', '수불 이력'], ['/stock-transfers', '창고 이동'], ['/stock-adjustments', '재고 조정']] },
  { key: 'system', label: '시스템', icon: <SettingOutlined />, links: [['/users', '사용자'], ['/audit-logs', '감사 로그']] },
] as const

type Credentials = { username: string; password: string }
const demoUsers = ['admin', 'purchase', 'sales', 'warehouse']

function Login() {
  const auth = useAuth()
  const [form] = Form.useForm<Credentials>()
  const location = useLocation()
  const navigate = useNavigate()
  const from = typeof location.state?.from === 'string' && /^\/(?![\\/])/.test(location.state.from) && !location.state.from.startsWith('/login')
    ? location.state.from : '/'
  const login = useMutation({
    mutationFn: async (values: Credentials) => (await api.post<LoginResponse>('/auth/login', values)).data,
    onError: (error) => showFieldErrors(form, error),
    onSuccess: (response) => {
      auth.login(response)
      navigate(from, { replace: true })
    },
  })
  if (auth.token) return <Navigate to={from} replace />
  return <main className="login">
    <Card className="login-card">
      <div className="brand-mark"><DatabaseOutlined /></div>
      <Typography.Title level={2}>유통 ERP</Typography.Title>
      <Form form={form} layout="vertical" requiredMark={false} onFinish={(values) => { if (!login.isPending) login.mutate(values) }}>
        <Form.Item label="아이디" name="username" rules={[{ required: true }]}><Input size="large" autoComplete="username" autoFocus /></Form.Item>
        <Form.Item label="비밀번호" name="password" rules={[{ required: true }]}><Input.Password size="large" autoComplete="current-password" /></Form.Item>
        <Button type="primary" htmlType="submit" size="large" loading={login.isPending} block>로그인</Button>
      </Form>
      <Divider plain>데모 계정</Divider>
      <Space wrap>
        {demoUsers.map((name) => <Button key={name} size="small" onClick={() => form.setFieldsValue({ username: name, password: `${name}1234` })}>{name}</Button>)}
      </Space>
    </Card>
  </main>
}

function Shell() {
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
    { key: '/', icon: <BarChartOutlined />, label: <Link to="/">대시보드</Link> },
    ...groups.filter((entry) => entry.key !== 'system' || user.role === 'ADMIN').map((entry) => ({
      key: entry.key, icon: entry.icon, label: entry.label,
      children: entry.links.map(([path, title]) => ({ key: path, label: <Link to={path}>{title}</Link> })),
    })),
  ]
  return <Layout className="shell">
    <Layout.Sider width={218}>
      <Link className="brand" to="/"><DatabaseOutlined /><span>유통 ERP</span></Link>
      <Menu theme="dark" mode="inline" selectedKeys={[section]} defaultOpenKeys={groups.map((entry) => entry.key)} items={items} />
    </Layout.Sider>
    <Layout>
      <Layout.Header className="topbar">
        <Space><Typography.Text strong>{user.name}</Typography.Text><Tag bordered={false} color="blue">{roles[user.role]}</Tag>
          <Button type="text" icon={<LogoutOutlined />} onClick={logout}>로그아웃</Button></Space>
      </Layout.Header>
      <Layout.Content className="workspace">
        {group && <Breadcrumb className="breadcrumb" items={[{ title: group.label }, { title: <Link to={section}>{label}</Link> }]} />}
        {forbiddenKey === key ? <Forbidden /> : <Outlet />}
      </Layout.Content>
    </Layout>
  </Layout>
}

function ApiMessages() {
  const { message } = AntApp.useApp()
  useEffect(() => {
    const receive = (event: Event) => void message.error((event as CustomEvent<{ message: string }>).detail.message)
    apiErrors.addEventListener('error', receive)
    return () => apiErrors.removeEventListener('error', receive)
  }, [message])
  return null
}

export function App() {
  return <AuthProvider>
    <ApiMessages />
    <Routes>
      <Route path="/login" element={<Login />} />
      <Route element={<RequireRole />}>
        <Route element={<Shell />}>
          <Route index element={<Dashboard />} />
          <Route path="items" element={<MasterPage key="items" path="/items" />} />
          <Route path="partners" element={<MasterPage key="partners" path="/partners" />} />
          <Route path="warehouses" element={<MasterPage key="warehouses" path="/warehouses" />} />
          <Route path="purchase-orders">
            <Route index element={<Orders key="purchase" kind="purchase" />} />
            <Route path=":id" element={<OrderDetail key="purchase" kind="purchase" />} />
            <Route element={<RequireRole roles={['ADMIN', 'PURCHASE']} />}>
              <Route path="new" element={<OrderForm key="purchase-new" kind="purchase" />} />
              <Route path=":id/edit" element={<OrderForm key="purchase-edit" kind="purchase" />} />
            </Route>
          </Route>
          <Route path="sales-orders">
            <Route index element={<Orders key="sales" kind="sales" />} />
            <Route path=":id" element={<OrderDetail key="sales" kind="sales" />} />
            <Route element={<RequireRole roles={['ADMIN', 'SALES']} />}>
              <Route path="new" element={<OrderForm key="sales-new" kind="sales" />} />
              <Route path=":id/edit" element={<OrderForm key="sales-edit" kind="sales" />} />
            </Route>
          </Route>
          <Route path="goods-receipts" element={<Documents key="receipts" path="/goods-receipts" />} />
          <Route path="shipments" element={<Documents key="shipments" path="/shipments" />} />
          <Route path="purchase-returns" element={<Returns key="purchase" path="/purchase-returns" />} />
          <Route path="sales-returns" element={<Returns key="sales" path="/sales-returns" />} />
          <Route path="stocks" element={<Stocks />} />
          <Route path="stock-ledger" element={<Ledger />} />
          <Route path="stock-transfers" element={<Documents key="transfers" path="/stock-transfers" />} />
          <Route path="stock-adjustments" element={<Documents key="adjustments" path="/stock-adjustments" />} />
          <Route element={<RequireRole roles={['ADMIN']} />}>
            <Route path="users" element={<MasterPage key="users" path="/users" />} />
            <Route path="audit-logs" element={<Audit />} />
          </Route>
          <Route path="*" element={<Result status="404" title="페이지를 찾을 수 없습니다" extra={<Link to="/">대시보드로 돌아가기</Link>} />} />
        </Route>
      </Route>
    </Routes>
  </AuthProvider>
}
