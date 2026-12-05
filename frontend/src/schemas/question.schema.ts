import { z } from 'zod'
import { mediaSchema } from './media.schema'

export const difficultySchema = z.enum(['easy', 'medium', 'hard'])
export type Difficulty = z.infer<typeof difficultySchema>

export const questionTypeSchema = z.enum(['multiple_choice', 'true_false', 'fill_in_group', 'essay'])
export type QuestionType = z.infer<typeof questionTypeSchema>

const baseQuestion = {
  id: z.string().min(1),
  points: z.number().positive(),
  stem: z.string().min(1),
  media: z.array(mediaSchema).optional(),
  topic: z.string().optional(),
  tags: z.array(z.string()).optional(),
  difficulty: difficultySchema.optional(),
  explanation: z.string().optional(),
  workedSteps: z.array(z.string()).optional(),
}

export const choiceOptionSchema = z.object({
  id: z.string().min(1),
  text: z.string(),
  media: mediaSchema.optional(),
})

export const multipleChoiceSchema = z.object({
  ...baseQuestion,
  type: z.literal('multiple_choice'),
  options: z.array(choiceOptionSchema).min(2),
  correctOptionIds: z.array(z.string()).min(1),
})

export const trueFalseSchema = z.object({
  ...baseQuestion,
  type: z.literal('true_false'),
  correctAnswer: z.boolean(),
  referenceReason: z.string().min(1),
})

export const blankSchema = z.object({
  id: z.string().min(1),
  inputType: z.enum(['number', 'text', 'select', 'radio', 'checkbox']),
  answer: z.union([z.string(), z.number(), z.array(z.string())]),
  decimals: z.number().int().min(0).optional(),
  tolerance: z.number().min(0).optional(),
  unit: z.string().optional(),
  options: z.array(z.object({ id: z.string().min(1), label: z.string() })).optional(),
  weight: z.number().positive().optional(),
})

export const fillInGroupSchema = z.object({
  ...baseQuestion,
  type: z.literal('fill_in_group'),
  template: z.string().min(1),
  blanks: z.array(blankSchema).min(1),
})

export const essayQuestionSchema = z.object({
  ...baseQuestion,
  type: z.literal('essay'),
  referenceAnswer: z.string().min(1),
  rubricPoints: z.array(z.string().min(1)).optional(),
  placeholder: z.string().optional(),
  minRows: z.number().int().min(3).max(20).optional(),
  scored: z.boolean().optional(),
})

export const questionSchema = z.discriminatedUnion('type', [
  multipleChoiceSchema,
  trueFalseSchema,
  fillInGroupSchema,
  essayQuestionSchema,
])

export type ChoiceOption = z.infer<typeof choiceOptionSchema>
export type MultipleChoice = z.infer<typeof multipleChoiceSchema>
export type TrueFalse = z.infer<typeof trueFalseSchema>
export type Blank = z.infer<typeof blankSchema>
export type FillInGroup = z.infer<typeof fillInGroupSchema>
export type EssayQuestion = z.infer<typeof essayQuestionSchema>
export type Question = z.infer<typeof questionSchema>

export const QUESTION_TYPE_LABEL: Record<QuestionType, string> = {
  fill_in_group: 'Fill-in / Worksheet',
  multiple_choice: 'Multiple Choice',
  true_false: 'True / False',
  essay: 'Essay',
}

export const DIFFICULTY_LABEL: Record<Difficulty, string> = {
  easy: 'Easy',
  medium: 'Medium',
  hard: 'Hard',
}
