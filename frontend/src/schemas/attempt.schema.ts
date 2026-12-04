import type { Difficulty, QuestionType } from './question.schema'

export type AttemptStatus = 'IN_PROGRESS' | 'SUBMITTED'

/** Answer value per question, keyed by question id. */
export type McAnswer = { optionIds: string[] }
export type TfAnswer = { value: boolean | null; reason: string }
export type FigBlankValue = string | string[]
export type FigAnswer = { blanks: Record<string, FigBlankValue> }
export type EssayAnswer = { text: string }
export type AnswerValue = McAnswer | TfAnswer | FigAnswer | EssayAnswer
export type SelfGradeValue = boolean | number

export interface AttemptConfig {
  timerMinutes: number | null
  shuffleQuestions: boolean
  shuffleOptions: boolean
  allowPause: boolean
  showCalculator: boolean
  openBook: boolean
}

export interface QuestionScore {
  questionId: string
  type: QuestionType
  topic: string | null
  difficulty?: Difficulty
  earned: number
  max: number
  status: 'correct' | 'partial' | 'wrong' | 'unanswered' | 'pending'
}

export interface ScoreBreakdown {
  perQuestion: QuestionScore[]
  perType: Record<string, { earned: number; max: number }>
  perTopic: Record<string, { earned: number; max: number }>
}

export interface Attempt {
  id: string
  packageId: string
  course: string
  section: string
  status: AttemptStatus
  sourceAttemptId: string | null
  questionOrder: string[]
  optionOrders: Record<string, string[]>
  config: AttemptConfig
  startedAt: string
  endsAt: string | null
  pausedAt: string | null
  totalPausedMs: number
  submittedAt: string | null
  elapsedSeconds: number
  currentIndex: number
  answers: Record<string, AnswerValue>
  flags: string[]
  scratchpad: Record<string, string>
  selfGrades: Record<string, SelfGradeValue>
  scoreEarned: number | null
  scoreMax: number | null
  scoreBreakdown: ScoreBreakdown | null
  revision: number
  updatedAt: string
}
