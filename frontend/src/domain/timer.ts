// Timestamp-driven timer math (never relies on setInterval decrementing).

export type TimerSeverity = 'normal' | 'warning' | 'critical' | 'expired'

export interface TimerSnapshot {
  timed: boolean
  paused: boolean
  remainingMs: number | null
  elapsedMs: number
  severity: TimerSeverity
  formatted: string
}

export function computeTimerSnapshot(params: {
  startedAt: string
  endsAt: string | null
  pausedAt: string | null
  totalPausedMs: number
  configuredMinutes: number | null
  nowMs?: number
}): TimerSnapshot {
  const now = params.nowMs ?? Date.now()
  const effectiveNow = params.pausedAt ? Date.parse(params.pausedAt) : now
  const startedMs = Date.parse(params.startedAt)
  const elapsedMs = Math.max(0, effectiveNow - startedMs - (params.totalPausedMs || 0))

  if (!params.endsAt) {
    return {
      timed: false,
      paused: !!params.pausedAt,
      remainingMs: null,
      elapsedMs,
      severity: 'normal',
      formatted: formatClock(Math.floor(elapsedMs / 1000)),
    }
  }

  const endsMs = Date.parse(params.endsAt)
  const remainingMs = Math.max(0, endsMs - effectiveNow)
  const totalMs = (params.configuredMinutes ?? 60) * 60_000

  let severity: TimerSeverity = 'normal'
  if (remainingMs <= 0) severity = 'expired'
  else if (remainingMs <= 60_000) severity = 'critical'
  else if (totalMs > 0 && remainingMs <= totalMs * 0.1) severity = 'warning'

  return {
    timed: true,
    paused: !!params.pausedAt,
    remainingMs,
    elapsedMs,
    severity,
    formatted: formatClock(Math.ceil(remainingMs / 1000)),
  }
}

export function formatClock(totalSeconds: number): string {
  const s = Math.max(0, Math.floor(totalSeconds))
  const hours = Math.floor(s / 3600)
  const mins = Math.floor((s % 3600) / 60)
  const secs = s % 60
  const pad = (n: number) => String(n).padStart(2, '0')
  return hours > 0 ? `${hours}:${pad(mins)}:${pad(secs)}` : `${pad(mins)}:${pad(secs)}`
}

export function resumeTimerState(params: {
  endsAt: string | null
  pausedAt: string | null
  totalPausedMs: number
  nowMs?: number
}): { endsAt: string | null; pausedAt: null; totalPausedMs: number } {
  if (!params.pausedAt) {
    return { endsAt: params.endsAt, pausedAt: null, totalPausedMs: params.totalPausedMs }
  }
  const now = params.nowMs ?? Date.now()
  const delta = Math.max(0, now - Date.parse(params.pausedAt))
  const nextEndsAt = params.endsAt
    ? new Date(Date.parse(params.endsAt) + delta).toISOString()
    : null
  return {
    endsAt: nextEndsAt,
    pausedAt: null,
    totalPausedMs: params.totalPausedMs + delta,
  }
}
