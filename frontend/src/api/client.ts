import axios from 'axios'
import type { FormInstance } from 'antd'
import type { QueryClient } from '@tanstack/react-query'

export type ApiError = {
  status: number
  code:
    | 'VALIDATION_ERROR'
    | 'INSUFFICIENT_STOCK'
    | 'UNAUTHORIZED'
    | 'FORBIDDEN'
    | 'NOT_FOUND'
    | 'DUPLICATE'
    | 'INVALID_STATUS'
    | 'CONCURRENT_MODIFICATION'
    | 'INTERNAL_ERROR'
  message: string
  fieldErrors?: { field: string; message: string }[]
}

export const tokenKey = 'erp.v1.accessToken'
export const api = axios.create({ baseURL: '/api' })
export const apiErrors = new EventTarget()

api.interceptors.request.use((config) => {
  const token = localStorage.getItem(tokenKey)
  if (token && config.url !== '/auth/login') config.headers.set('Authorization', `Bearer ${token}`)
  return config
})

api.interceptors.response.use(undefined, (error: unknown) => {
  if (
    axios.isAxiosError(error) &&
    error.response?.status === 401 &&
    error.config?.url !== '/auth/login'
  ) {
    const token = localStorage.getItem(tokenKey)
    if (token && error.config?.headers.get('Authorization') === `Bearer ${token}`) {
      localStorage.removeItem(tokenKey)
      window.dispatchEvent(new Event('erp:unauthorized'))
    }
  }
  return Promise.reject(error)
})

export function errorBody(error: unknown) {
  return axios.isAxiosError<ApiError>(error) ? error.response?.data : undefined
}

export function notifyError(error: unknown, client: QueryClient) {
  const body = errorBody(error)
  const status = axios.isAxiosError(error) ? error.response?.status : undefined
  const isLogin = axios.isAxiosError(error) && error.config?.url === '/auth/login'
  let message = body?.message ?? '요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.'
  if (isLogin && status === 401) message = '아이디 또는 비밀번호가 올바르지 않습니다.'
  if (body?.code === 'CONCURRENT_MODIFICATION') {
    message = '다른 사용자가 먼저 수정했습니다. 새로고침합니다.'
    void client.invalidateQueries()
  }
  apiErrors.dispatchEvent(new CustomEvent('error', { detail: { message, status } }))
}

export function showFieldErrors(
  form: FormInstance,
  error: unknown,
  mapField?: (field: string) => string,
) {
  const fields = errorBody(error)?.fieldErrors ?? []
  form.setFields(
    fields.map(({ field, message }) => ({
      name: (mapField?.(field) ?? field)
        .match(/[^.[\]]+/g)
        ?.map((part) => (/^\d+$/.test(part) ? Number(part) : part)) ?? [field],
      errors: [message],
    })),
  )
}

export async function get<T>(path: string, params?: object, signal?: AbortSignal) {
  return (await api.get<T>(path, { params, signal })).data
}
