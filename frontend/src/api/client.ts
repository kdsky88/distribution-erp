import axios from 'axios'
import type { ApiError } from './types'

export const tokenKey = 'erp.accessToken'
export const api = axios.create({ baseURL: '/api' })

api.interceptors.request.use((config) => {
  const token = localStorage.getItem(tokenKey)
  if (token && config.url !== '/auth/login') config.headers.set('Authorization', `Bearer ${token}`)
  return config
})

api.interceptors.response.use(undefined, (error: unknown) => {
  if (axios.isAxiosError(error) && error.response?.status === 401 && error.config?.url !== '/auth/login') {
    const token = localStorage.getItem(tokenKey)
    if (token && error.config?.headers.get('Authorization') === `Bearer ${token}`) {
      localStorage.removeItem(tokenKey)
      window.dispatchEvent(new Event('erp:unauthorized'))
    }
  }
  return Promise.reject(error)
})

export function errorMessage(error: unknown) {
  if (axios.isAxiosError<ApiError>(error) && error.response?.data?.message) return error.response.data.message
  return '요청을 처리하지 못했습니다. 잠시 후 다시 시도해 주세요.'
}

export async function get<T>(path: string, params?: object, signal?: AbortSignal) {
  return (await api.get<T>(path, { params, signal })).data
}
