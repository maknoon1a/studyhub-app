import { z } from 'zod'
import { difficultySchema, questionSchema } from './question.schema'

export const packageSchema = z.object({
  id: z.string().min(1),
  course: z.string().min(1),
  section: z.string().min(1),
  title: z.string().min(1),
  description: z.string().default(''),
  suggestedMinutes: z.number().int().min(1).max(300),
  topics: z.array(z.string()).default([]),
  difficulty: difficultySchema,
  allowOpenBook: z.boolean().optional(),
  cheatSheet: z.string().optional(),
  questions: z.array(questionSchema).min(1),
})

export type Package = z.infer<typeof packageSchema>

/** Package as returned by the backend (adds timestamps; cheatSheet may be null). */
export interface PackageDetail extends Omit<Package, 'cheatSheet' | 'allowOpenBook'> {
  allowOpenBook: boolean
  builtIn?: boolean
  cheatSheet: string | null
  createdAt: string
  updatedAt: string
}

export interface PackageSummary {
  id: string
  course: string
  section: string
  title: string
  description: string
  suggestedMinutes: number
  topics: string[]
  difficulty: 'easy' | 'medium' | 'hard'
  allowOpenBook: boolean
  builtIn?: boolean
  questionCount: number
  typeCounts: Record<string, number>
  totalPoints: number
  attemptCount: number
  bestScorePercent: number | null
  lastScorePercent: number | null
  inProgressAttemptId: string | null
  createdAt: string
  updatedAt: string
}
