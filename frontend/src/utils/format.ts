const ZONE = 'Asia/Jakarta'

/** 03 Des 2026 */
export function tanggal(iso: string | null | undefined): string {
  if (!iso) return '-'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return '-'
  return new Intl.DateTimeFormat('id-ID', {
    timeZone: ZONE,
    day: '2-digit',
    month: 'short',
    year: 'numeric',
  }).format(d)
}

/** 03 Des 2026 · 13.20 */
export function tanggalJam(iso: string | null | undefined): string {
  if (!iso) return '-'
  const d = new Date(iso)
  if (Number.isNaN(d.getTime())) return '-'
  const jam = new Intl.DateTimeFormat('id-ID', {
    timeZone: ZONE,
    hour: '2-digit',
    minute: '2-digit',
    hourCycle: 'h23',
  }).format(d)
  return `${tanggal(iso)} · ${jam}`
}

/** Human duration: 1 jam 5 menit, 12 menit, 45 detik. */
export function durasi(totalSeconds: number): string {
  const s = Math.max(0, Math.round(totalSeconds))
  const h = Math.floor(s / 3600)
  const m = Math.floor((s % 3600) / 60)
  const sec = s % 60
  if (h > 0) return m > 0 ? `${h} jam ${m} menit` : `${h} jam`
  if (m > 0) return sec > 0 && m < 10 ? `${m} menit ${sec} detik` : `${m} menit`
  return `${sec} detik`
}

/** Number with Indonesian decimal comma, trimming trailing zeros. */
export function angka(value: number, maxDecimals = 1): string {
  return value.toLocaleString('id-ID', { maximumFractionDigits: maxDecimals })
}

export function persen(value: number | null | undefined): string {
  if (value === null || value === undefined || Number.isNaN(value)) return '-'
  return `${angka(value, 1)}%`
}
