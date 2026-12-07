import { useEffect, useState } from 'react'
import { App as AntApp, Button, Card, Form, Input, Layout, Menu, Result, Space, Spin, Tag, Typography } from 'antd'
import { AppstoreOutlined, BarChartOutlined, ContactsOutlined, DatabaseOutlined, LogoutOutlined, ShoppingCartOutlined } from '@ant-design/icons'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, Navigate, Outlet, Route, Routes, useLocation, useNavigate } from 'react-router-dom'
import { api, get, tokenKey } from './api/client'
import type { LoginRequest, LoginResponse, User } from './api/types'
import { Dashboard } from './pages/Dashboard'
import { Items, Partners } from './pages/Masters'
import { Stock } from './pages/Stock'
import { CreateOrder, OrderDetail, Orders } from './pages/Orders'

const menu = [
  { key: '/', icon: <BarChartOutlined />, label: <Link to="/">대시보드</Link> },
  { key: '/items', icon: <AppstoreOutlined />, label: <Link to="/items">품목</Link> },
  { key: '/partners', icon: <ContactsOutlined />, label: <Link to="/partners">거래처</Link> },
  { key: '/stock', icon: <DatabaseOutlined />, label: <Link to="/stock">재고</Link> },
  { key: '/orders', icon: <ShoppingCartOutlined />, label: <Link to="/orders">주문</Link> },
]

function Login({ onLogin }: { onLogin: (response: LoginResponse) => void }) {
  const login = useMutation({
    mutationFn: async (values: LoginRequest) => (await api.post<LoginResponse>('/auth/login', values)).data,
    onSuccess: onLogin,
  })

  return <main className="login">
    <Card className="login-card">
      <div className="brand-mark"><DatabaseOutlined /></div>
      <Typography.Title level={2}>ERP 로그인</Typography.Title>
      <Form<LoginRequest> layout="vertical" requiredMark={false} onFinish={(values) => login.mutate(values)}>
        <Form.Item label="아이디" name="username" rules={[{ required: true }]}><Input size="large" autoComplete="username" autoFocus /></Form.Item>
        <Form.Item label="비밀번호" name="password" rules={[{ required: true }]}><Input.Password size="large" autoComplete="current-password" /></Form.Item>
        <Button type="primary" htmlType="submit" size="large" loading={login.isPending} block>로그인</Button>
      </Form>
    </Card>
  </main>
}

function Shell({ user, logout }: { user: User; logout: () => void }) {
  const { pathname } = useLocation()
  const [collapsed, setCollapsed] = useState(false)
  return <Layout className="shell">
    <Layout.Sider breakpoint="md" collapsed={collapsed} onCollapse={setCollapsed} collapsedWidth={60} width={208} trigger={null}>
      <Link className="brand" to="/"><DatabaseOutlined /><span>{collapsed ? 'ERP' : 'ERP 관리'}</span></Link>
      <Menu theme="dark" mode="inline" selectedKeys={['/' + (pathname.split('/')[1] ?? '')]} items={menu} />
    </Layout.Sider>
    <Layout>
      <Layout.Header className="topbar">
        <Space wrap>
          <Tag bordered={false} color={user.role === 'ADMIN' ? 'blue' : 'default'}>{user.role}</Tag>
          <Typography.Text strong>{user.name}</Typography.Text>
          <Button type="text" icon={<LogoutOutlined />} onClick={logout}>로그아웃</Button>
        </Space>
      </Layout.Header>
      <Layout.Content className="workspace"><Outlet /></Layout.Content>
    </Layout>
  </Layout>
}

export function App({ errors }: { errors: EventTarget }) {
  const [token, setToken] = useState(() => localStorage.getItem(tokenKey))
  const { message } = AntApp.useApp()
  const navigate = useNavigate()
  const client = useQueryClient()
  const me = useQuery({ queryKey: ['me', token], queryFn: ({ signal }) => get<User>('/auth/me', undefined, signal), enabled: Boolean(token) })

  useEffect(() => {
    const onError = (event: Event) => void message.error((event as CustomEvent<string>).detail)
    const onUnauthorized = () => {
      setToken(null)
      client.clear()
      navigate('/login', { replace: true })
    }
    errors.addEventListener('error', onError)
    window.addEventListener('erp:unauthorized', onUnauthorized)
    return () => {
      errors.removeEventListener('error', onError)
      window.removeEventListener('erp:unauthorized', onUnauthorized)
    }
  }, [client, errors, message, navigate])

  const logout = () => {
    localStorage.removeItem(tokenKey)
    setToken(null)
    client.clear()
    navigate('/login', { replace: true })
  }

  return <Routes>
    <Route path="/login" element={token ? <Navigate to="/" replace /> : <Login onLogin={({ accessToken, user }) => {
      localStorage.setItem(tokenKey, accessToken)
      client.setQueryData(['me', accessToken], user)
      setToken(accessToken)
      navigate('/', { replace: true })
    }} />} />
    <Route element={!token ? <Navigate to="/login" replace /> : me.data ? <Shell user={me.data} logout={logout} /> : me.isError ?
      <Result status="error" title="사용자 정보를 불러오지 못했습니다" extra={<Space><Button onClick={() => void me.refetch()}>다시 시도</Button><Button onClick={logout}>로그아웃</Button></Space>} /> :
      <div className="center"><Spin size="large" /></div>}>
      <Route index element={<Dashboard />} />
      <Route path="items" element={<Items admin={me.data?.role === 'ADMIN'} />} />
      <Route path="partners" element={<Partners admin={me.data?.role === 'ADMIN'} />} />
      <Route path="stock" element={<Stock />} />
      <Route path="orders" element={<Orders />} />
      <Route path="orders/new" element={<CreateOrder />} />
      <Route path="orders/:id" element={<OrderDetail />} />
      <Route path="*" element={<Result status="404" title="페이지를 찾을 수 없습니다" extra={<Link to="/">대시보드로 돌아가기</Link>} />} />
    </Route>
  </Routes>
}
