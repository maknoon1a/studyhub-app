import type { Package } from '@/schemas/package.schema'
import { packageSchema } from '@/schemas/package.schema'
import type { Blank, Question } from '@/schemas/question.schema'

export interface ValidationResult<T> {
  valid: boolean
  items: T[]
  errors: string[]
  warnings: string[]
  assetRefs: string[]
}

function findTokensInsideLatex(template: string): string[] {
  const offending: string[] = []
  const mathRegex = /\$\$[\s\S]*?\$\$|(?<!\\)\$(?!\$)[^\n$]+?(?<!\\)\$/g
  let match: RegExpExecArray | null
  while ((match = mathRegex.exec(template)) !== null) {
    const segment = match[0]
    const tokens = segment.match(/\{\{[\w-]+\}\}/g)
    if (tokens) {
      for (const tok of tokens) {
        if (!offending.includes(tok)) offending.push(tok)
      }
    }
  }
  return offending
}

function extractTemplateTokens(template: string): string[] {
  const found: string[] = []
  const re = /\{\{([\w-]+)\}\}/g
  let m: RegExpExecArray | null
  while ((m = re.exec(template)) !== null) {
    if (m[1] && !found.includes(m[1])) found.push(m[1])
  }
  return found
}

function collectAssetRefsFromMedia(
  media: { kind: string; src?: string }[] | undefined,
  bucket: Set<string>,
) {
  if (!media) return
  for (const m of media) {
    if (m.kind === 'image' && m.src?.trim().startsWith('asset:')) {
      bucket.add(m.src.trim().slice('asset:'.length).trim())
    }
  }
}

function validateBlankCrossFields(qId: string, blank: Blank, errors: string[]) {
  if (blank.inputType === 'radio' || blank.inputType === 'select' || blank.inputType === 'checkbox') {
    if (!blank.options || blank.options.length < 2) {
      errors.push(
        `Soal ${qId}: blank "${blank.id}" bertipe "${blank.inputType}" wajib memiliki minimal 2 opsi.`,
      )
    } else {
      const optIds = new Set(blank.options.map((o) => o.id))
      const ans = Array.isArray(blank.answer) ? blank.answer : [String(blank.answer)]
      for (const a of ans) {
        if (!optIds.has(String(a))) {
          errors.push(
            `Soal ${qId}: jawaban blank "${blank.id}" ("${a}") tidak ditemukan di daftar opsi.`,
          )
        }
      }
    }
  }

  if (blank.inputType === 'number') {
    const vals = Array.isArray(blank.answer) ? blank.answer : [blank.answer]
    const allNumeric = vals.every((v) => {
      if (typeof v === 'number') return Number.isFinite(v)
      const n = Number(String(v).replace(',', '.').trim())
      return String(v).trim() !== '' && Number.isFinite(n)
    })
    if (!allNumeric) {
      errors.push(
        `Soal ${qId}: blank "${blank.id}" bertipe "number" wajib memiliki jawaban numerik yang valid.`,
      )
    }
  }
}

function validateQuestionCrossFields(
  prefix: string,
  q: Question,
  errors: string[],
  assetBucket: Set<string>,
) {
  const qLabel = `${prefix}Soal ${q.id}`
  collectAssetRefsFromMedia(q.media, assetBucket)

  if (q.media) {
    for (const [mIdx, m] of q.media.entries()) {
      if (m.kind === 'image' && !m.src?.trim()) {
        errors.push(`${qLabel}: media #${mIdx + 1} bertipe "image" wajib memiliki field "src".`)
      }
      if ((m.kind === 'svg' || m.kind === 'mermaid') && !m.code?.trim()) {
        errors.push(`${qLabel}: media #${mIdx + 1} bertipe "${m.kind}" wajib memiliki field "code".`)
      }
    }
  }

  if (q.type === 'multiple_choice') {
    const seenOpt = new Set<string>()
    for (const opt of q.options) {
      if (seenOpt.has(opt.id)) {
        errors.push(`${qLabel}: ID opsi "${opt.id}" duplikat.`)
      }
      seenOpt.add(opt.id)
      if (opt.media) collectAssetRefsFromMedia([opt.media], assetBucket)
    }
    for (const cid of q.correctOptionIds) {
      if (!seenOpt.has(cid)) {
        errors.push(`${qLabel}: correctOptionIds mengandung "${cid}" yang tidak ada di daftar options.`)
      }
    }
  } else if (q.type === 'true_false') {
    if (!q.referenceReason.trim()) {
      errors.push(`${qLabel}: field "referenceReason" wajib diisi.`)
    }
  } else if (q.type === 'essay') {
    if (!q.referenceAnswer.trim()) {
      errors.push(`${qLabel}: field "referenceAnswer" wajib diisi.`)
    }
  } else {
    // fill_in_group
    const latexTokens = findTokensInsideLatex(q.template)
    for (const tok of latexTokens) {
      errors.push(
        `${qLabel}: token "${tok}" berada di dalam delimiter LaTeX ($...$). Pindahkan token ke luar delimiter.`,
      )
    }

    const seenBlank = new Set<string>()
    for (const b of q.blanks) {
      if (seenBlank.has(b.id)) {
        errors.push(`${qLabel}: ID blank "${b.id}" duplikat.`)
      }
      seenBlank.add(b.id)
      validateBlankCrossFields(q.id, b, errors)
    }

    const usedTokens = extractTemplateTokens(q.template)
    const usedSet = new Set(usedTokens)
    for (const tok of usedTokens) {
      if (!seenBlank.has(tok)) {
        errors.push(
          `${qLabel}: token "{{${tok}}}" dipakai di template tetapi tidak didefinisikan di daftar blanks.`,
        )
      }
    }
    for (const b of q.blanks) {
      if (!usedSet.has(b.id)) {
        errors.push(
          `${qLabel}: blank "${b.id}" didefinisikan di daftar blanks tetapi tidak muncul sebagai "{{${b.id}}}" di template.`,
        )
      }
    }
  }
}

function formatZodPathError(prefix: string, rawObj: Record<string, unknown>, path: PropertyKey[], message: string): string {
  // Produce friendly Indonesian messages for common missing fields like blanks[].answer
  if (path[0] === 'questions' && typeof path[1] === 'number') {
    const qArr = Array.isArray(rawObj.questions) ? rawObj.questions : []
    const qRaw = qArr[path[1]] as Record<string, unknown> | undefined
    const qId = typeof qRaw?.id === 'string' && qRaw.id ? qRaw.id : `#${path[1] + 1}`

    if (path[2] === 'blanks' && typeof path[3] === 'number') {
      const bArr = Array.isArray(qRaw?.blanks) ? qRaw.blanks : []
      const bRaw = bArr[path[3]] as Record<string, unknown> | undefined
      const bId = typeof bRaw?.id === 'string' && bRaw.id ? bRaw.id : `#${path[3] + 1}`
      const field = path[4] ? String(path[4]) : 'properti'
      if (message.toLowerCase().includes('required') || message.toLowerCase().includes('undefined') || message.toLowerCase().includes('invalid input')) {
        return `${prefix}Soal ${qId}: blank "${bId}" tidak memiliki field "${field}" yang valid.`
      }
      return `${prefix}Soal ${qId}: blank "${bId}" (${field}) — ${message}`
    }

    const field = path.slice(2).map(String).join('.')
    return `${prefix}Soal ${qId}${field ? ` (${field})` : ''}: ${message}`
  }

  const field = path.map(String).join('.')
  return `${prefix}${field ? `Field "${field}": ` : ''}${message}`
}

export function validatePracticeImport(
  rawJson: string,
  defaults: { course: string; section: string; overrideTarget: boolean },
  knownAssetNames: Set<string> = new Set(),
): ValidationResult<Package> {
  const errors: string[] = []
  const warnings: string[] = []
  const items: Package[] = []
  const assetBucket = new Set<string>()

  if (!rawJson.trim()) {
    return { valid: false, items: [], errors: ['JSON tidak boleh kosong.'], warnings: [], assetRefs: [] }
  }

  let parsed: unknown
  try {
    parsed = JSON.parse(rawJson)
  } catch (e) {
    const msg = e instanceof Error ? e.message : 'Sintaks JSON rusak'
    return {
      valid: false,
      items: [],
      errors: [`Format JSON tidak valid: ${msg}`],
      warnings: [],
      assetRefs: [],
    }
  }

  const rawList = Array.isArray(parsed) ? parsed : [parsed]
  if (rawList.length === 0) {
    return { valid: false, items: [], errors: ['Array JSON kosong — tidak ada paket untuk diimpor.'], warnings: [], assetRefs: [] }
  }

  rawList.forEach((entry, idx) => {
    const prefix = rawList.length > 1 ? `Paket #${idx + 1} · ` : ''
    if (!entry || typeof entry !== 'object' || Array.isArray(entry)) {
      errors.push(`${prefix}Item harus berupa objek JSON paket.`)
      return
    }
    const obj = { ...(entry as Record<string, unknown>) }
    if (!obj.id || typeof obj.id !== 'string' || !obj.id.trim()) {
      obj.id = `${defaults.course.toLowerCase()}-${defaults.section}-${Date.now().toString(36)}-${idx + 1}`
    }
    if (defaults.overrideTarget || !obj.course) {
      obj.course = defaults.course.toUpperCase()
    }
    if (defaults.overrideTarget || !obj.section) {
      obj.section = defaults.section
    }
    if (obj.suggestedMinutes === undefined) {
      obj.suggestedMinutes = 45
    }
    if (!obj.difficulty) {
      obj.difficulty = 'medium'
    }

    const res = packageSchema.safeParse(obj)
    if (!res.success) {
      for (const issue of res.error.issues) {
        errors.push(formatZodPathError(prefix, obj, issue.path, issue.message))
      }
      return
    }

    const pkg = res.data
    const seenQ = new Set<string>()
    for (const q of pkg.questions) {
      if (seenQ.has(q.id)) {
        errors.push(`${prefix}ID soal "${q.id}" duplikat di dalam paket.`)
      }
      seenQ.add(q.id)
      validateQuestionCrossFields(prefix, q, errors, assetBucket)
    }

    items.push(pkg)
  })

  for (const name of assetBucket) {
    if (knownAssetNames.size > 0 && !knownAssetNames.has(name)) {
      warnings.push(
        `Referensi gambar "asset:${name}" belum ditemukan di daftar aset. Unggah gambar bernama "${name}" di tab Aset Gambar agar tidak fallback.`,
      )
    }
  }

  return {
    valid: errors.length === 0 && items.length > 0,
    items: errors.length === 0 ? items : [],
    errors,
    warnings,
    assetRefs: Array.from(assetBucket),
  }
}
