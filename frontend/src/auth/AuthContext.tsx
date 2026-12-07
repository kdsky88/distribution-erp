import { createContext, useContext, useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Navigate, Outlet, useLocation, useNavigate } from 'react-router-dom'
import { Button, Result, Skeleton, Space } from 'antd'
import { get, tokenKey } from '../api/client'
import type { Role, User } from '../api/types'

export type LoginResponse = { accessToken: string; user: User }
const AuthContext = createContext<{
  token: string | null
  user?: User
  failed: boolean
  retry: () => void
  login: (response: LoginResponse) => void
  logout: () => void
} | null>(null)

export function AuthProvider({ children }: { children: ReactNode }) {
  const [token, setToken] = useState(() => localStorage.getItem(tokenKey))
  const client = useQueryClient()
  const navigate = useNavigate()
  const location = useLocation()
  const me = useQuery({ queryKey: ['me', token], queryFn: ({ signal }) => get<User>('/auth/me', undefined, signal), enabled: Boolean(token) })

  useEffect(() => {
    const expire = () => {
      setToken(null)
      client.clear()
      navigate('/login', { replace: true, state: { from: location.pathname + location.search } })
    }
    window.addEventListener('erp:unauthorized', expire)
    return () => window.removeEventListener('erp:unauthorized', expire)
  }, [client, location.pathname, location.search, navigate])

  return <AuthContext.Provider value={{
    token, user: me.data, failed: me.isError, retry: () => void me.refetch(),
    login: ({ accessToken, user }) => {
      localStorage.setItem(tokenKey, accessToken)
      client.setQueryData(['me', accessToken], user)
      setToken(accessToken)
    },
    logout: () => {
      localStorage.removeItem(tokenKey)
      setToken(null)
      client.clear()
      navigate('/login', { replace: true })
    },
  }}>{children}</AuthContext.Provider>
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('AuthProvider is required')
  return context
}

export function Forbidden() {
  return <Result status="403" title="권한이 없습니다" />
}

export function RequireRole({ roles }: { roles?: Role[] }) {
  const { token, user, failed, retry, logout } = useAuth()
  const location = useLocation()
  if (!token) return <Navigate to="/login" replace state={{ from: location.pathname + location.search }} />
  if (!user) return failed
    ? <Result status="error" title="사용자 정보를 불러오지 못했습니다" extra={<Space><Button onClick={retry}>다시 시도</Button><Button onClick={logout}>로그아웃</Button></Space>} />
    : <div className="workspace"><Skeleton active /></div>
  return roles && !roles.includes(user.role) ? <Forbidden /> : <Outlet />
}
