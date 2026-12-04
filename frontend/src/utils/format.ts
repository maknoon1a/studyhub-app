const ZONE = 'Asia/Jakarta'

/** Dec 04, 2026 */
export function tanggal(iso: string | null | undefined): string {
  if (!iso) return '—'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return '—'
  return new Intl.DateTimeFormat('en-US', {
    timeZone: ZONE,
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  }).format(d)
}

/** Dec 04, 2026 · 14:55 */
export function tanggalJam(iso: string | null | undefined): string {
  if (!iso) return '—'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return '—'
  const jam = new Intl.DateTimeFormat('en-GB', {
    timeZone: ZONE,
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).format(d)
  return `${tanggal(iso)} · ${jam}`
}

/** Human duration: 1h 5m, 12m, 45s. */
export function durasi(totalSeconds: number): string {
  const s = Math.max(0, Math.round(totalSeconds))
  const h = Math.floor(s / 3600)
  const m = Math.floor((s % 3600) / 60)
  const sec = s % 60
  if (h > 0) return m > 0 ? `${h}h ${m}m` : `${h}h`
  if (m > 0) return sec > 0 && m < 10 ? `${m}m ${sec}s` : `${m}m`
  return `${sec}s`
}

/** Clean decimal formatting trimming trailing zeros. */
export function angka(value: number, maxDecimals = 1): string {
  return value.toLocaleString('en-US', { maximumFractionDigits: maxDecimals })
}

export function persen(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(value)) return '—'
  return `${angka(value, 1)}%`
}
