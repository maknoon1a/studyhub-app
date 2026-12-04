import axios from 'axios'

export const AUTH_TOKEN_KEY = 'studyhub:auth_token'

/** Single API client. In dev, Vite proxies /api to the Spring Boot monolith on :8080. */
export const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL || '',
  timeout: 20000,
})

api.interceptors.request.use((config) => {
  try {
    const token = localStorage.getItem(AUTH_TOKEN_KEY)
    if (token) {
      config.headers = config.headers ?? {}
      config.headers.Authorization = `Bearer ${token}`
    }
  } catch {
    // ignore storage errors
  }
  return config
})

let unauthorizedHandler: (() => void) | null = null
export function setUnauthorizedHandler(fn: () => void) {
  unauthorizedHandler = fn
}

api.interceptors.response.use(
  (res) => res,
  (err) => {
    const status = err?.response?.status
    const url: string = err?.config?.url ?? ''
    if (status === 401 && !url.includes('/api/auth/login') && !url.includes('/api/auth/register')) {
      unauthorizedHandler?.()
    }
    return Promise.reject(err)
  },
)

/** Envelope used by every backend endpoint: { status, message, timestamp, data }. */
export interface BaseResponse<T> {
  status: number
  message: string
  timestamp: string
  data: T
}

export async function unwrap<T>(request: Promise<{ data: BaseResponse<T> }>): Promise<T> {
  const response = await request
  return response.data.data
}
