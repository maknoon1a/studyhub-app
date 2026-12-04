// Tolerant input normalization & precision-aware numeric comparison.

export interface NumberParseResult {
  empty: boolean
  valid: boolean
  value: number | null
  normalized: string
}

const NUMBER_PATTERN = /^[+-]?(?:\d+(?:\.\d*)?|\.\d+)(?:[eE][+-]?\d+)?$/

/**
 * Normalizes user numeric input:
 * - trims outer whitespace and internal spaces around leading sign
 * - converts Unicode minus signs (−, –, —) to ASCII '-'
 * - converts Indonesian decimal comma (0,5) to dot (0.5)
 * - accepts leading dot (.5) and trailing zeros (0.500)
 */
export function parseUserNumber(raw: string | number | null | undefined): NumberParseResult {
  if (raw === null || raw === undefined) {
    return { empty: true, valid: true, value: null, normalized: '' }
  }
  const trimmed = String(raw).trim()
  if (!trimmed) {
    return { empty: true, valid: true, value: null, normalized: '' }
  }

  // Replace Unicode minus/dashes and decimal comma; strip spaces right after leading sign
  let normalized = trimmed
    .replace(/[\u2212\u2013\u2014\uFE63\uFF0D]/g, '-')
    .replace(/\s+/g, '')

  // Only treat comma as decimal separator when there is no dot and at most one comma
  if (normalized.includes(',') && !normalized.includes('.')) {
    const commaCount = (normalized.match(/,/g) ?? []).length
    if (commaCount === 1) {
      normalized = normalized.replace(',', '.')
    }
  }

  if (!NUMBER_PATTERN.test(normalized)) {
    return { empty: false, valid: false, value: null, normalized }
  }
  const num = Number(normalized)
  if (!Number.isFinite(num)) {
    return { empty: false, valid: false, value: null, normalized }
  }
  return { empty: false, valid: true, value: num, normalized }
}

/**
 * Computes numeric tolerance from Blank metadata.
 * Default decimals = 3, default tolerance = 0.5 * 10^-decimals (or tiny epsilon for 0 decimals).
 */
export function resolveNumericTolerance(decimals?: number, tolerance?: number): number {
  if (tolerance !== undefined && tolerance >= 0) return tolerance
  const d = decimals ?? 3
  if (d <= 0) return 1e-9
  return 0.5 * Math.pow(10, -d) + 1e-12
}

export function isNumericMatch(
  raw: string | undefined,
  expected: number | string | string[],
  decimals?: number,
  tolerance?: number,
): boolean {
  const parsed = parseUserNumber(raw)
  if (!parsed.valid || parsed.value === null) return false

  const targets = Array.isArray(expected) ? expected : [expected]
  const tol = resolveNumericTolerance(decimals, tolerance)
  return targets.some((target) => {
    const t = typeof target === 'number' ? target : parseUserNumber(target).value
    if (t === null || !Number.isFinite(t)) return false
    return Math.abs(parsed.value! - t) <= tol
  })
}

export function normalizeTextAnswer(raw: string | undefined): string {
  return (raw ?? '')
    .trim()
    .toLowerCase()
    .replace(/[\u2212\u2013\u2014]/g, '-')
    .replace(/∞/g, 'inf')
    .replace(/\s+/g, ' ')
    .replace(/\s*([,:;/])\s*/g, '$1')
}

function compactTextKey(norm: string): string {
  return norm.replace(/\s+/g, '')
}

export function isTextMatch(raw: string | undefined, expected: string | number | string[]): boolean {
  const norm = normalizeTextAnswer(raw)
  if (!norm) return false
  const stripped = norm.startsWith('(') && norm.endsWith(')') ? norm.slice(1, -1).trim() : norm
  const alternatives = Array.isArray(expected) ? expected : [String(expected)]
  return alternatives.some((alt) => {
    const exp = normalizeTextAnswer(String(alt))
    if (exp === norm || exp === stripped) return true
    // Allow space-insensitive matching when expected token has no spaces (e.g. "xvy", "4,x", "10.0.0.1/24")
    if (!exp.includes(' ') && (compactTextKey(norm) === exp || compactTextKey(stripped) === exp)) {
      return true
    }
    return false
  })
}
