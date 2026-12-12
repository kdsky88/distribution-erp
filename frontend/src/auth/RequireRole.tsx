import { Button, Result, Skeleton, Space } from 'antd'
import { Navigate, Outlet, useLocation } from 'react-router-dom'
import { useAuth } from './AuthContext'
import { can } from './permissions'
import type { Permission } from './permissions'

export function Forbidden() {
  return <Result status="403" title="권한이 없습니다" />
}

export function RequireRole({ permission = 'auth.read' }: { permission?: Permission }) {
  const { token, user, failed, retry, logout } = useAuth()
  const location = useLocation()
  if (!token)
    return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  if (!user)
    return failed ? (
      <Result
        status="error"
        title="사용자 정보를 불러오지 못했습니다"
        extra={
          <Space>
            <Button onClick={retry}>다시 시도</Button>
            <Button onClick={logout}>로그아웃</Button>
          </Space>
        }
      />
    ) : (
      <div className="workspace">
        <Skeleton active />
      </div>
    )
  if (!can(user, permission)) return <Forbidden />
  return <Outlet />
}
