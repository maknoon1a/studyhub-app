import axios from 'axios'

export interface ApiErrorInfo {
  status: number | null
  message: string
  data: unknown
}

const NETWORK_MESSAGE =
  'Server Study Hub tidak bisa dihubungi. Pastikan backend (port 8080) dan database sedang berjalan.'

export function parseApiError(error: unknown, fallback = 'Terjadi kesalahan. Coba lagi.'): ApiErrorInfo {
  if (!axios.isAxiosError(error)) {
    return { status: null, message: error instanceof Error ? error.message : fallback, data: null }
  }
  if (!error.response) return { status: null, message: NETWORK_MESSAGE, data: null }
  const { status, data } = error.response
  const body = (data ?? {}) as { message?: unknown; data?: unknown }
  const message = typeof body.message === 'string' && body.message.trim() ? body.message : fallback
  return { status, message, data: body.data ?? null }
}
