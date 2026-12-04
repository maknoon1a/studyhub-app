export type TemplateSegment =
  | { kind: 'text'; text: string }
  | { kind: 'blank'; blankId: string }

export type ParsedTemplateBlock =
  | { kind: 'spacer' }
  | { kind: 'heading'; level: number; segments: TemplateSegment[] }
  | { kind: 'bullet'; marker: string; segments: TemplateSegment[] }
  | { kind: 'paragraph'; segments: TemplateSegment[] }
  | { kind: 'table'; headers: TemplateSegment[][]; rows: TemplateSegment[][][] }

export function tokenizeTemplateInline(line: string): TemplateSegment[] {
  const parts = line.split(/(\{\{[\w-]+\}\})/g)
  const out: TemplateSegment[] = []
  for (const p of parts) {
    if (!p) continue
    const m = /^\{\{([\w-]+)\}\}$/.exec(p)
    if (m?.[1]) out.push({ kind: 'blank', blankId: m[1] })
    else out.push({ kind: 'text', text: p })
  }
  return out
}

function isTableRow(line: string): boolean {
  const t = line.trim()
  return t.startsWith('|') && t.endsWith('|') && t.length >= 3
}

function isTableSeparator(line: string): boolean {
  const cells = splitTableCells(line)
  return cells.length > 0 && cells.every((c) => /^:?-{2,}:?$/.test(c.trim()))
}

function splitTableCells(line: string): string[] {
  const t = line.trim()
  const inner = t.slice(1, t.length - 1)
  return inner.split('|').map((c) => c.trim())
}

export function parseFillInTemplate(template: string): ParsedTemplateBlock[] {
  const lines = template.split(/\r?\n/)
  const blocks: ParsedTemplateBlock[] = []
  let i = 0

  while (i < lines.length) {
    const rawLine = lines[i]!
    const trimmed = rawLine.trim()

    if (!trimmed) {
      blocks.push({ kind: 'spacer' })
      i++
      continue
    }

    // Markdown pipe table (requires at least 2 pipe lines, optionally with header separator on row 2)
    if (isTableRow(trimmed) && i + 1 < lines.length && isTableRow(lines[i + 1]!)) {
      const tableLines: string[] = []
      while (i < lines.length && isTableRow(lines[i]!)) {
        tableLines.push(lines[i]!.trim())
        i++
      }
      if (tableLines.length >= 2 && isTableSeparator(tableLines[1]!)) {
        const headers = splitTableCells(tableLines[0]!).map(tokenizeTemplateInline)
        const rows = tableLines
          .slice(2)
          .map((rowLine) => splitTableCells(rowLine).map(tokenizeTemplateInline))
        blocks.push({ kind: 'table', headers, rows })
      } else {
        const rows = tableLines.map((rowLine) => splitTableCells(rowLine).map(tokenizeTemplateInline))
        blocks.push({ kind: 'table', headers: [], rows })
      }
      continue
    }

    const h = /^(#{1,5})\s+(.*)$/.exec(trimmed)
    if (h) {
      blocks.push({ kind: 'heading', level: h[1]!.length, segments: tokenizeTemplateInline(h[2]!) })
      i++
      continue
    }
    const b = /^[-*]\s+(.*)$/.exec(trimmed)
    if (b) {
      blocks.push({ kind: 'bullet', marker: '•', segments: tokenizeTemplateInline(b[1]!) })
      i++
      continue
    }
    const ol = /^(\d+\.)\s+(.*)$/.exec(trimmed)
    if (ol) {
      blocks.push({ kind: 'bullet', marker: ol[1]!, segments: tokenizeTemplateInline(ol[2]!) })
      i++
      continue
    }

    blocks.push({ kind: 'paragraph', segments: tokenizeTemplateInline(trimmed) })
    i++
  }

  return blocks
}
