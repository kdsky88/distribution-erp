import { Button, Card, Divider, Form, Input, Space, Typography } from 'antd'
import { DatabaseOutlined } from '@ant-design/icons'
import { useMutation } from '@tanstack/react-query'
import { Navigate, useLocation, useNavigate } from 'react-router-dom'
import { api, showFieldErrors } from '../../api/client'
import { useAuth } from '../../auth/AuthContext'
import type { LoginResponse } from '../../auth/AuthContext'

type Credentials = { username: string; password: string }
const demoUsers = ['admin', 'purchase', 'sales', 'warehouse']

export function LoginPage() {
  const auth = useAuth()
  const [form] = Form.useForm<Credentials>()
  const location = useLocation()
  const navigate = useNavigate()
  const from =
    typeof location.state?.from === 'string' &&
    /^\/(?![\\/])/.test(location.state.from) &&
    !location.state.from.startsWith('/login')
      ? location.state.from
      : '/'
  const login = useMutation({
    mutationFn: async (values: Credentials) =>
      (await api.post<LoginResponse>('/auth/login', values)).data,
    onError: (error) => showFieldErrors(form, error),
    onSuccess: (response) => {
      auth.login(response)
      navigate(from, { replace: true })
    },
  })
  if (auth.token) return <Navigate to={from} replace />
  return (
    <main className="login">
      <Card className="login-card">
        <div className="brand-mark">
          <DatabaseOutlined />
        </div>
        <Typography.Title level={2}>유통 ERP</Typography.Title>
        <Form
          form={form}
          layout="vertical"
          requiredMark={false}
          onFinish={(values) => {
            if (!login.isPending) login.mutate(values)
          }}
        >
          <Form.Item label="아이디" name="username" rules={[{ required: true }]}>
            <Input size="large" autoComplete="username" autoFocus />
          </Form.Item>
          <Form.Item label="비밀번호" name="password" rules={[{ required: true }]}>
            <Input.Password size="large" autoComplete="current-password" />
          </Form.Item>
          <Button type="primary" htmlType="submit" size="large" loading={login.isPending} block>
            로그인
          </Button>
        </Form>
        <Divider plain>데모 계정</Divider>
        <Space wrap>
          {demoUsers.map((name) => (
            <Button
              key={name}
              size="small"
              onClick={() => form.setFieldsValue({ username: name, password: `${name}1234` })}
            >
              {name}
            </Button>
          ))}
        </Space>
      </Card>
    </main>
  )
}
