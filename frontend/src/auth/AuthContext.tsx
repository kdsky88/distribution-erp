import { createContext, useContext, useEffect, useState } from 'react'
import type { ReactNode } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useLocation, useNavigate } from 'react-router-dom'
import { get, tokenKey } from '../api/client'
import type { User } from '../api/types'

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
  const me = useQuery({
    queryKey: ['me', token],
    queryFn: ({ signal }) => get<User>('/auth/me', undefined, signal),
    enabled: Boolean(token),
  })

  useEffect(() => {
    const expire = () => {
      setToken(null)
      client.clear()
      navigate('/login', { replace: true, state: { from: location.pathname + location.search } })
    }
    window.addEventListener('erp:unauthorized', expire)
    return () => window.removeEventListener('erp:unauthorized', expire)
  }, [client, location.pathname, location.search, navigate])

  return (
    <AuthContext.Provider
      value={{
        token,
        user: me.data,
        failed: me.isError,
        retry: () => void me.refetch(),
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
      }}
    >
      {children}
    </AuthContext.Provider>
  )
}

export function useAuth() {
  const context = useContext(AuthContext)
  if (!context) throw new Error('AuthProvider is required')
  return context
}
