// Safe recursive-descent scientific calculator parser (no eval / Function).

type Token =
  | { type: 'num'; value: number }
  | { type: 'id'; value: string }
  | { type: 'op'; value: '+' | '-' | '*' | '/' | '^' }
  | { type: 'lparen' }
  | { type: 'rparen' }

function tokenize(input: string): Token[] {
  const clean = input
    .replace(/[\u2212\u2013]/g, '-')
    .replace(/×/g, '*')
    .replace(/÷/g, '/')
    .replace(/π/g, 'pi')
    .replace(/,/g, '.')
    .trim()

  const tokens: Token[] = []
  let i = 0
  while (i < clean.length) {
    const ch = clean[i]!
    if (/\s/.test(ch)) {
      i++
      continue
    }
    if (/[0-9.]/.test(ch)) {
      let j = i
      while (j < clean.length && /[0-9.]/.test(clean[j]!)) j++
      if (j < clean.length && (clean[j] === 'e' || clean[j] === 'E')) {
        const next = clean[j + 1]
        if (next && /[0-9+-]/.test(next)) {
          j++
          if (clean[j] === '+' || clean[j] === '-') j++
          while (j < clean.length && /[0-9]/.test(clean[j]!)) j++
        }
      }
      const num = Number(clean.slice(i, j))
      if (!Number.isFinite(num)) throw new Error('Angka tidak valid')
      tokens.push({ type: 'num', value: num })
      i = j
      continue
    }
    if (/[a-zA-Z_]/.test(ch)) {
      let j = i
      while (j < clean.length && /[a-zA-Z0-9_]/.test(clean[j]!)) j++
      tokens.push({ type: 'id', value: clean.slice(i, j).toLowerCase() })
      i = j
      continue
    }
    if (ch === '+' || ch === '-' || ch === '*' || ch === '/' || ch === '^') {
      tokens.push({ type: 'op', value: ch })
      i++
      continue
    }
    if (ch === '(') {
      tokens.push({ type: 'lparen' })
      i++
      continue
    }
    if (ch === ')') {
      tokens.push({ type: 'rparen' })
      i++
      continue
    }
    throw new Error(`Karakter tidak dikenali: "${ch}"`)
  }
  return tokens
}

export function evaluateExpression(expr: string, angleUnit: 'rad' | 'deg' = 'rad'): number {
  const tokens = tokenize(expr)
  if (tokens.length === 0) throw new Error('Ekspresi kosong')
  let pos = 0

  const peek = () => tokens[pos]
  const consume = () => tokens[pos++]

  function toRad(v: number) {
    return angleUnit === 'deg' ? (v * Math.PI) / 180 : v
  }

  function parseAddSub(): number {
    let left = parseMulDiv()
    while (peek()?.type === 'op' && (peek() as { value: string }).value.match(/^[+-]$/)) {
      const op = (consume() as { type: 'op'; value: '+' | '-' }).value
      const right = parseMulDiv()
      left = op === '+' ? left + right : left - right
    }
    return left
  }

  function parseMulDiv(): number {
    let left = parsePower()
    while (true) {
      const t = peek()
      if (t?.type === 'op' && (t.value === '*' || t.value === '/')) {
        consume()
        const right = parsePower()
        if (t.value === '/' && right === 0) throw new Error('Pembagian dengan nol')
        left = t.value === '*' ? left * right : left / right
      } else if (t?.type === 'lparen' || t?.type === 'id') {
        // Implicit multiplication: 2(3+4) or 2pi
        left = left * parsePower()
      } else {
        break
      }
    }
    return left
  }

  function parsePower(): number {
    const base = parseUnary()
    const t = peek()
    if (t?.type === 'op' && t.value === '^') {
      consume()
      const exp = parsePower()
      return Math.pow(base, exp)
    }
    return base
  }

  function parseUnary(): number {
    const t = peek()
    if (t?.type === 'op' && (t.value === '+' || t.value === '-')) {
      consume()
      const val = parseUnary()
      return t.value === '-' ? -val : val
    }
    return parsePrimary()
  }

  function parsePrimary(): number {
    const t = consume()
    if (!t) throw new Error('Ekspresi belum lengkap')
    if (t.type === 'num') return t.value
    if (t.type === 'lparen') {
      const val = parseAddSub()
      if (consume()?.type !== 'rparen') throw new Error('Kurung tutup ")" belum lengkap')
      return val
    }
    if (t.type === 'id') {
      if (t.value === 'pi') return Math.PI
      if (t.value === 'e') return Math.E
      if (peek()?.type !== 'lparen') throw new Error(`Gunakan kurung untuk fungsi ${t.value}(...)`)
      consume()
      const arg = parseAddSub()
      if (consume()?.type !== 'rparen') throw new Error(`Kurung tutup untuk ${t.value}(...) hilang`)
      switch (t.value) {
        case 'sin':
          return Math.sin(toRad(arg))
        case 'cos':
          return Math.cos(toRad(arg))
        case 'tan':
          return Math.tan(toRad(arg))
        case 'ln':
          if (arg <= 0) throw new Error('Domain ln(x) harus x > 0')
          return Math.log(arg)
        case 'log':
          if (arg <= 0) throw new Error('Domain log(x) harus x > 0')
          return Math.log10(arg)
        case 'exp':
          return Math.exp(arg)
        case 'sqrt':
          if (arg < 0) throw new Error('Domain sqrt(x) harus x >= 0')
          return Math.sqrt(arg)
        case 'abs':
          return Math.abs(arg)
        default:
          throw new Error(`Fungsi "${t.value}" tidak dikenal`)
      }
    }
    throw new Error('Sintaks tidak valid')
  }

  const result = parseAddSub()
  if (pos < tokens.length) throw new Error('Terdapat token sisa di akhir ekspresi')
  if (!Number.isFinite(result)) throw new Error('Hasil tidak terhingga (NaN/Infinity)')
  return result
}
