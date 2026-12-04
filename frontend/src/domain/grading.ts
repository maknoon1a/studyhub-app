import type {
  AnswerValue,
  EssayAnswer,
  FigAnswer,
  FigBlankValue,
  McAnswer,
  QuestionScore,
  ScoreBreakdown,
  SelfGradeValue,
  TfAnswer,
} from '@/schemas/attempt.schema'
import type {
  Blank,
  EssayQuestion,
  FillInGroup,
  MultipleChoice,
  Question,
  TrueFalse,
} from '@/schemas/question.schema'
import { isNumericMatch, isTextMatch, parseUserNumber } from './normalization'

export type QuestionAnswerState = 'unanswered' | 'partial' | 'answered' | 'missing_reason'

export function asMcAnswer(val: AnswerValue | undefined): McAnswer {
  if (val && 'optionIds' in val && Array.isArray(val.optionIds)) return val
  return { optionIds: [] }
}

export function asTfAnswer(val: AnswerValue | undefined): TfAnswer {
  if (val && 'value' in val) return { value: val.value, reason: val.reason ?? '' }
  return { value: null, reason: '' }
}

export function asFigAnswer(val: AnswerValue | undefined): FigAnswer {
  if (val && 'blanks' in val && val.blanks && typeof val.blanks === 'object') return val
  return { blanks: {} }
}

export function asEssayAnswer(val: AnswerValue | undefined): EssayAnswer {
  if (val && 'text' in val && typeof val.text === 'string') return val
  return { text: '' }
}

export function isBlankFilled(raw: FigBlankValue | undefined): boolean {
  if (Array.isArray(raw)) return raw.length > 0
  return (raw ?? '').trim() !== ''
}

export function getQuestionAnswerState(q: Question, raw: AnswerValue | undefined): QuestionAnswerState {
  if (q.type === 'multiple_choice') {
    const a = asMcAnswer(raw)
    return a.optionIds.length > 0 ? 'answered' : 'unanswered'
  }
  if (q.type === 'true_false') {
    const a = asTfAnswer(raw)
    if (a.value === null) return 'unanswered'
    if (a.value === false && !a.reason.trim()) return 'missing_reason'
    return 'answered'
  }
  if (q.type === 'essay') {
    const a = asEssayAnswer(raw)
    return a.text.trim().length > 0 ? 'answered' : 'unanswered'
  }
  const a = asFigAnswer(raw)
  const filled = q.blanks.filter((b) => isBlankFilled(a.blanks[b.id])).length
  if (filled === 0) return 'unanswered'
  return filled === q.blanks.length ? 'answered' : 'partial'
}

export function gradeBlank(
  blank: Blank,
  userRaw: FigBlankValue | undefined,
): {
  correct: boolean
  ratio: number
  answered: boolean
  invalidNumber: boolean
} {
  if (blank.inputType === 'checkbox') {
    const selected = Array.isArray(userRaw)
      ? userRaw
      : typeof userRaw === 'string' && userRaw.trim()
        ? userRaw.split(',').map((s) => s.trim()).filter(Boolean)
        : []
    if (selected.length === 0) {
      return { correct: false, ratio: 0, answered: false, invalidNumber: false }
    }
    const correctList = Array.isArray(blank.answer) ? blank.answer.map(String) : [String(blank.answer)]
    const correctSet = new Set(correctList)
    const selSet = new Set(selected)
    let hits = 0
    let wrongs = 0
    for (const id of selSet) {
      if (correctSet.has(id)) hits++
      else wrongs++
    }
    const ratio = correctSet.size > 0 ? Math.max(0, (hits - wrongs) / correctSet.size) : 0
    const correct = hits === correctSet.size && wrongs === 0
    return { correct, ratio, answered: true, invalidNumber: false }
  }

  const trimmed = (typeof userRaw === 'string' ? userRaw : Array.isArray(userRaw) ? userRaw.join(',') : '').trim()
  if (!trimmed) return { correct: false, ratio: 0, answered: false, invalidNumber: false }

  if (blank.inputType === 'number') {
    const parsed = parseUserNumber(trimmed)
    if (!parsed.valid) return { correct: false, ratio: 0, answered: true, invalidNumber: true }
    const correct = isNumericMatch(trimmed, blank.answer, blank.decimals, blank.tolerance)
    return { correct, ratio: correct ? 1 : 0, answered: true, invalidNumber: false }
  }
  if (blank.inputType === 'text') {
    const correct = isTextMatch(trimmed, blank.answer)
    return { correct, ratio: correct ? 1 : 0, answered: true, invalidNumber: false }
  }
  // select or radio: exact option id match
  const accepted = Array.isArray(blank.answer) ? blank.answer.map(String) : [String(blank.answer)]
  const correct = accepted.includes(trimmed)
  return { correct, ratio: correct ? 1 : 0, answered: true, invalidNumber: false }
}

function round2(n: number): number {
  return Math.round(n * 100) / 100
}

export function gradeMultipleChoice(q: MultipleChoice, raw: AnswerValue | undefined): QuestionScore {
  const a = asMcAnswer(raw)
  const selected = new Set(a.optionIds)
  if (selected.size === 0) {
    return { questionId: q.id, type: q.type, topic: q.topic ?? null, earned: 0, max: q.points, status: 'unanswered' }
  }

  const correctSet = new Set(q.correctOptionIds)
  if (correctSet.size === 1) {
    const onlyCorrect = q.correctOptionIds[0]!
    const isCorrect = selected.size === 1 && selected.has(onlyCorrect)
    return {
      questionId: q.id,
      type: q.type,
      topic: q.topic ?? null,
      earned: isCorrect ? q.points : 0,
      max: q.points,
      status: isCorrect ? 'correct' : 'wrong',
    }
  }

  let correctPicked = 0
  let wrongPicked = 0
  for (const id of selected) {
    if (correctSet.has(id)) correctPicked++
    else wrongPicked++
  }
  const ratio = Math.max(0, (correctPicked - wrongPicked) / correctSet.size)
  const earned = round2(q.points * ratio)
  const status =
    correctPicked === correctSet.size && wrongPicked === 0
      ? 'correct'
      : earned > 0
        ? 'partial'
        : 'wrong'

  return { questionId: q.id, type: q.type, topic: q.topic ?? null, earned, max: q.points, status }
}

export function gradeTrueFalse(
  q: TrueFalse,
  raw: AnswerValue | undefined,
  selfGrade?: SelfGradeValue,
): QuestionScore {
  const a = asTfAnswer(raw)
  if (a.value === null) {
    return { questionId: q.id, type: q.type, topic: q.topic ?? null, earned: 0, max: q.points, status: 'unanswered' }
  }

  const choiceCorrect = a.value === q.correctAnswer

  if (q.correctAnswer === true) {
    return {
      questionId: q.id,
      type: q.type,
      topic: q.topic ?? null,
      earned: choiceCorrect ? q.points : 0,
      max: q.points,
      status: choiceCorrect ? 'correct' : 'wrong',
    }
  }

  const choiceEarned = choiceCorrect ? q.points * 0.5 : 0
  if (!choiceCorrect) {
    return { questionId: q.id, type: q.type, topic: q.topic ?? null, earned: 0, max: q.points, status: 'wrong' }
  }
  if (selfGrade === undefined) {
    return {
      questionId: q.id,
      type: q.type,
      topic: q.topic ?? null,
      earned: round2(choiceEarned),
      max: q.points,
      status: 'pending',
    }
  }
  const accepted = typeof selfGrade === 'boolean' ? selfGrade : selfGrade >= 0.5
  const reasonEarned = accepted ? q.points * 0.5 : 0
  const earned = round2(choiceEarned + reasonEarned)
  return {
    questionId: q.id,
    type: q.type,
    topic: q.topic ?? null,
    earned,
    max: q.points,
    status: accepted ? 'correct' : 'partial',
  }
}

export function gradeEssay(
  q: EssayQuestion,
  raw: AnswerValue | undefined,
  selfGrade?: SelfGradeValue,
): QuestionScore {
  const a = asEssayAnswer(raw)
  if (!a.text.trim()) {
    return { questionId: q.id, type: q.type, topic: q.topic ?? null, earned: 0, max: q.points, status: 'unanswered' }
  }
  if (selfGrade === undefined) {
    return { questionId: q.id, type: q.type, topic: q.topic ?? null, earned: 0, max: q.points, status: 'pending' }
  }
  const ratio =
    typeof selfGrade === 'number'
      ? Math.min(1, Math.max(0, selfGrade))
      : selfGrade
        ? 1
        : 0
  const earned = round2(q.points * ratio)
  const status = ratio >= 0.99 ? 'correct' : ratio > 0 ? 'partial' : 'wrong'
  return { questionId: q.id, type: q.type, topic: q.topic ?? null, earned, max: q.points, status }
}

export function gradeFillInGroup(q: FillInGroup, raw: AnswerValue | undefined): QuestionScore {
  const a = asFigAnswer(raw)
  let totalWeight = 0
  let earnedWeight = 0
  let anyAnswered = false
  let allCorrect = true

  for (const blank of q.blanks) {
    const w = blank.weight ?? 1
    totalWeight += w
    const res = gradeBlank(blank, a.blanks[blank.id])
    if (res.answered) anyAnswered = true
    earnedWeight += w * res.ratio
    if (!res.correct) allCorrect = false
  }

  if (!anyAnswered) {
    return { questionId: q.id, type: q.type, topic: q.topic ?? null, earned: 0, max: q.points, status: 'unanswered' }
  }

  const earned = totalWeight > 0 ? round2((q.points * earnedWeight) / totalWeight) : 0
  const status = allCorrect ? 'correct' : earned > 0 ? 'partial' : 'wrong'
  return { questionId: q.id, type: q.type, topic: q.topic ?? null, earned, max: q.points, status }
}

export function gradeQuestion(
  q: Question,
  raw: AnswerValue | undefined,
  selfGrade?: SelfGradeValue,
): QuestionScore {
  const res =
    q.type === 'multiple_choice'
      ? gradeMultipleChoice(q, raw)
      : q.type === 'true_false'
        ? gradeTrueFalse(q, raw, selfGrade)
        : q.type === 'essay'
          ? gradeEssay(q, raw, selfGrade)
          : gradeFillInGroup(q, raw)
  return q.difficulty ? { ...res, difficulty: q.difficulty } : res
}

export function gradeAttempt(
  questions: Question[],
  answers: Record<string, AnswerValue>,
  selfGrades: Record<string, SelfGradeValue> = {},
): { scoreEarned: number; scoreMax: number; breakdown: ScoreBreakdown } {
  const perQuestion: QuestionScore[] = []
  const perType: Record<string, { earned: number; max: number }> = {}
  const perTopic: Record<string, { earned: number; max: number }> = {}

  let scoreEarned = 0
  let scoreMax = 0

  for (const q of questions) {
    const qs = gradeQuestion(q, answers[q.id], selfGrades[q.id])
    perQuestion.push(qs)
    scoreEarned += qs.earned
    scoreMax += qs.max

    const typeBucket = (perType[q.type] ??= { earned: 0, max: 0 })
    typeBucket.earned = round2(typeBucket.earned + qs.earned)
    typeBucket.max = round2(typeBucket.max + qs.max)

    if (q.topic) {
      const topicBucket = (perTopic[q.topic] ??= { earned: 0, max: 0 })
      topicBucket.earned = round2(topicBucket.earned + qs.earned)
      topicBucket.max = round2(topicBucket.max + qs.max)
    }
  }

  return {
    scoreEarned: round2(scoreEarned),
    scoreMax: round2(scoreMax),
    breakdown: { perQuestion, perType, perTopic },
  }
}

export function formatExpectedBlankAnswer(blank: Blank): string {
  if (blank.inputType === 'select' || blank.inputType === 'radio') {
    const id = Array.isArray(blank.answer) ? blank.answer[0] : String(blank.answer)
    return blank.options?.find((o) => o.id === id)?.label ?? String(id)
  }
  if (blank.inputType === 'checkbox') {
    const ids = Array.isArray(blank.answer) ? blank.answer.map(String) : [String(blank.answer)]
    return ids.map((id) => blank.options?.find((o) => o.id === id)?.label ?? id).join(' · ')
  }
  const base = Array.isArray(blank.answer) ? blank.answer.join(' / ') : String(blank.answer)
  return blank.unit ? `${base} ${blank.unit}` : base
}

export function formatUserBlankAnswer(blank: Blank, raw: FigBlankValue | undefined): string {
  if (blank.inputType === 'checkbox') {
    const ids = Array.isArray(raw) ? raw : typeof raw === 'string' && raw ? raw.split(',') : []
    if (ids.length === 0) return '(empty)'
    return ids.map((id) => blank.options?.find((o) => o.id === id)?.label ?? id).join(' · ')
  }
  const str = (typeof raw === 'string' ? raw : '').trim()
  if (!str) return '(empty)'
  if (blank.inputType === 'select' || blank.inputType === 'radio') {
    return blank.options?.find((o) => o.id === str)?.label ?? str
  }
  return blank.unit ? `${str} ${blank.unit}` : str
}
