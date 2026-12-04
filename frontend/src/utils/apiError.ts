import axios from 'axios'

export interface ApiErrorInfo {
  status: number | null
  message: string
  data: unknown
}

const NETWORK_MESSAGE =
  'Unable to reach the Study Hub server. Make sure the backend service and database are running.'

export function parseApiError(error: unknown, fallback = 'Something went wrong. Please try again.'): ApiErrorInfo {
  if (!axios.isAxiosError(error)) {
    return { status: null, message: error instanceof Error ? error.message : fallback, data: null }
  }
  if (!error.response) return { status: null, message: NETWORK_MESSAGE, data: null }
  const { status, data } = error.response
  const body = (data ?? {}) as { message?: unknown; data?: unknown }
  const message = typeof body.message === 'string' && body.message.trim() ? body.message : fallback
  return { status, message, data: body.data ?? null }
}
