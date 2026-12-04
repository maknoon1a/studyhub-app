import { z } from 'zod'

export const mediaSchema = z
  .object({
    kind: z.enum(['image', 'svg', 'mermaid']),
    src: z.string().optional(),
    code: z.string().optional(),
    alt: z.string().min(1, 'alt wajib diisi'),
    caption: z.string().optional(),
  })
  .superRefine((m, ctx) => {
    if (m.kind === 'image' && !m.src) {
      ctx.addIssue({ code: 'custom', message: 'media "image" wajib punya field "src"', path: ['src'] })
    }
    if ((m.kind === 'svg' || m.kind === 'mermaid') && !m.code) {
      ctx.addIssue({ code: 'custom', message: `media "${m.kind}" wajib punya field "code"`, path: ['code'] })
    }
  })

export type Media = z.infer<typeof mediaSchema>
