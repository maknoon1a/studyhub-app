import MarkdownIt from 'markdown-it'
import katex from 'katex'
import DOMPurify from 'dompurify'

const md = new MarkdownIt({
  html: false,
  linkify: true,
  breaks: true,
  typographer: false,
})

const PURIFY_CONFIG = {
  ADD_TAGS: [
    'math',
    'semantics',
    'mrow',
    'mi',
    'mo',
    'mn',
    'ms',
    'mtext',
    'msup',
    'msub',
    'msubsup',
    'mfrac',
    'msqrt',
    'mroot',
    'mtable',
    'mtr',
    'mtd',
    'mover',
    'munder',
    'munderover',
    'mspace',
    'mpadded',
    'mphantom',
    'menclose',
    'annotation',
    'svg',
    'path',
    'line',
    'rect',
    'g',
  ],
  ADD_ATTR: [
    'encoding',
    'xmlns',
    'mathvariant',
    'stretchy',
    'fence',
    'separator',
    'lspace',
    'rspace',
    'columnalign',
    'rowspacing',
    'columnspacing',
    'displaystyle',
    'scriptlevel',
    'aria-hidden',
    'viewBox',
    'preserveAspectRatio',
    'd',
    'width',
    'height',
    'focusable',
    'role',
    'fill',
    'stroke',
    'stroke-width',
    'x',
    'y',
    'x1',
    'y1',
    'x2',
    'y2',
  ],
}

/**
 * Renders Markdown + LaTeX ($...$ inline and $$...$$ display) into sanitized HTML.
 * Extracts code spans and math blocks prior to markdown-it so subscripts/backslashes stay intact.
 */
export function renderRichHtml(source: string | null | undefined, inline = false): string {
  if (!source) return ''

  const placeholders: string[] = []
  const stash = (html: string) => {
    const idx = placeholders.push(html) - 1
    return `XSHMATHX${idx}X`
  }

  // 1. Protect fenced code blocks & inline code spans before matching $ delimiters
  const codeProtected: string[] = []
  let text = source.replace(/(```[\s\S]*?```|`[^`\n]+`)/g, (match) => {
    const idx = codeProtected.push(match) - 1
    return `XSHCODEX${idx}X`
  })

  // 2. Display math $$...$$
  text = text.replace(/\$\$([\s\S]+?)\$\$/g, (_match, expr: string) => {
    const html = katex.renderToString(expr.trim(), {
      displayMode: true,
      throwOnError: false,
      strict: false,
    })
    return stash(`<div class="math-block">${html}</div>`)
  })

  // 3. Inline math $...$ (avoid matching escaped \$ or empty $$)
  text = text.replace(/(?<!\\)\$(?!\$)([^\n$]+?)(?<!\\)\$/g, (_match, expr: string) => {
    const html = katex.renderToString(expr.trim(), {
      displayMode: false,
      throwOnError: false,
      strict: false,
    })
    return stash(html)
  })

  // 4. Restore code spans so markdown-it renders them normally
  text = text.replace(/XSHCODEX(\d+)X/g, (_m, i: string) => codeProtected[Number(i)] ?? '')

  // 5. Render Markdown
  let rendered = inline ? md.renderInline(text) : md.render(text)

  // 6. Restore KaTeX HTML placeholders
  rendered = rendered.replace(/XSHMATHX(\d+)X/g, (_m, i: string) => placeholders[Number(i)] ?? '')

  // 7. Sanitize output
  return DOMPurify.sanitize(rendered, PURIFY_CONFIG)
}

export function sanitizeSvg(code: string): string {
  return DOMPurify.sanitize(code, {
    USE_PROFILES: { svg: true, svgFilters: true, html: true },
    ADD_TAGS: ['foreignObject', 'style'],
    HTML_INTEGRATION_POINTS: { foreignobject: true },
    FORBID_TAGS: ['script', 'iframe', 'object', 'embed', 'form'],
    FORBID_ATTR: ['onerror', 'onload', 'onclick', 'onmouseover', 'onfocus', 'onblur'],
  })
}
