import type { Attempt, QuestionScore } from '@/schemas/attempt.schema'
import type { PackageDetail, PackageSummary } from '@/schemas/package.schema'
import type { Difficulty } from '@/schemas/question.schema'

/**
 * Official ETS TOEFL ITP Level 1 Converted Score Tables.
 * - Section 2 (Structure & Written Expression): 0..40 raw correct -> 20..68 scaled
 * - Section 3 (Reading Comprehension): 0..50 raw correct -> 21..67 scaled
 */
const SWE_SCALE_40 = [
  20, 20, 21, 22, 23, 25, 26, 27, 29, 31, 33, 35, 36, 37, 38, 40, 40, 41, 42, 43, 44,
  45, 46, 47, 48, 49, 50, 51, 52, 53, 54, 55, 56, 57, 58, 60, 61, 63, 65, 67, 68,
] as const

const READING_SCALE_50 = [
  21, 22, 23, 23, 24, 25, 26, 27, 28, 28, 29, 30, 31, 32, 34, 35, 36, 37, 38, 39, 40,
  41, 42, 43, 43, 44, 45, 46, 46, 47, 48, 48, 49, 50, 51, 52, 52, 53, 54, 54, 55,
  56, 57, 58, 59, 60, 61, 63, 65, 66, 67,
] as const

export type CefrCode = 'A2' | 'B1' | 'B2' | 'C1' | 'C2'

export interface CefrInfo {
  code: CefrCode
  title: string
  shortLabel: string
  tone: 'neutral' | 'warning' | 'info' | 'success'
  toeflRange: string
  indexRange: string
}

export const CEFR_BANDS: Record<CefrCode, CefrInfo> = {
  C2: {
    code: 'C2',
    title: 'Mastery / Proficient',
    shortLabel: 'C2 · Mastery',
    tone: 'success',
    toeflRange: '627–677',
    indexRange: '≥ 88',
  },
  C1: {
    code: 'C1',
    title: 'Effective Operational Proficiency',
    shortLabel: 'C1 · Advanced',
    tone: 'success',
    toeflRange: '543–626',
    indexRange: '75–87,9',
  },
  B2: {
    code: 'B2',
    title: 'Upper Intermediate',
    shortLabel: 'B2 · Upper-Int',
    tone: 'info',
    toeflRange: '460–542',
    indexRange: '60–74,9',
  },
  B1: {
    code: 'B1',
    title: 'Intermediate',
    shortLabel: 'B1 · Intermediate',
    tone: 'warning',
    toeflRange: '337–459',
    indexRange: '45–59,9',
  },
  A2: {
    code: 'A2',
    title: 'Elementary / Pre-Intermediate',
    shortLabel: 'A2 · Elementary',
    tone: 'neutral',
    toeflRange: '310–336',
    indexRange: '< 45',
  },
}

export function cefrFromToeflScore(score: number): CefrInfo {
  if (score >= 627) return CEFR_BANDS.C2
  if (score >= 543) return CEFR_BANDS.C1
  if (score >= 460) return CEFR_BANDS.B2
  if (score >= 337) return CEFR_BANDS.B1
  return CEFR_BANDS.A2
}

export function cefrFromProficiencyIndex(index: number): CefrInfo {
  if (index >= 88) return CEFR_BANDS.C2
  if (index >= 75) return CEFR_BANDS.C1
  if (index >= 60) return CEFR_BANDS.B2
  if (index >= 45) return CEFR_BANDS.B1
  return CEFR_BANDS.A2
}

export function scaleSweRaw(correct: number, total: number): number {
  if (total <= 0) return SWE_SCALE_40[0]
  const normalized = Math.max(0, Math.min(40, Math.round((correct / total) * 40)))
  return SWE_SCALE_40[normalized] ?? 20
}

export function scaleReadingRaw(correct: number, total: number): number {
  if (total <= 0) return READING_SCALE_50[0]
  const normalized = Math.max(0, Math.min(50, Math.round((correct / total) * 50)))
  return READING_SCALE_50[normalized] ?? 21
}

export function projectToeflItpScore(sweScaled: number, readingScaled: number): number {
  const projected = Math.round(((sweScaled + readingScaled) / 2) * 10)
  return Math.max(310, Math.min(677, projected))
}

export interface TryoutToeflScore {
  sweCorrect: number
  sweTotal: number
  sweScaled: number
  readingCorrect: number
  readingTotal: number
  readingScaled: number
  projectedTotal: number
  cefr: CefrInfo
  answeredCount: number
  totalQuestions: number
  unansweredCount: number
  isComplete: boolean
}

function parseQuestionNumber(questionId: string): number | null {
  const m = /^q(\d+)$/i.exec(questionId.trim())
  return m ? Number(m[1]) : null
}

function isReadingQuestion(qs: QuestionScore, fallbackIndex: number, total: number): boolean {
  const topic = (qs.topic ?? '').toLowerCase()
  if (
    topic.includes('reading') ||
    topic.includes('passage') ||
    topic.includes('inference') ||
    topic.includes('factual') ||
    topic.includes('rhetorical') ||
    topic.includes('insert text') ||
    topic.includes('vocabulary in context') ||
    topic.includes('simplification') ||
    topic.includes('main idea') ||
    topic.includes('summary')
  ) {
    return true
  }
  if (
    topic.includes('structure') ||
    topic.includes('written expression') ||
    topic.includes('error') ||
    topic.includes('clause') ||
    topic.includes('agreement') ||
    topic.includes('inversion') ||
    topic.includes('parallel')
  ) {
    return false
  }
  const qNum = parseQuestionNumber(qs.questionId)
  if (total === 90 && qNum !== null) {
    return qNum > 40
  }
  // Fallback proportional split matching 40/90 S&WE and 50/90 Reading
  const split = Math.round((total * 40) / 90)
  return fallbackIndex >= split
}

/**
 * Computes the official ETS TOEFL ITP scaled scores (Section 2 S&WE + Section 3 Reading)
 * and projects the combined score onto the authentic 310–677 TOEFL ITP scale (excluding Listening).
 */
export function computeTryoutToeflScore(
  perQuestion: QuestionScore[],
  expectedTotalQuestions?: number,
): TryoutToeflScore | null {
  if (!perQuestion.length) return null
  const totalQuestions = Math.max(perQuestion.length, expectedTotalQuestions ?? perQuestion.length)

  let sweTotal = 0
  let sweCorrect = 0
  let readingTotal = 0
  let readingCorrect = 0
  let unansweredCount = 0

  perQuestion.forEach((qs, idx) => {
    const isReading = isReadingQuestion(qs, idx, totalQuestions)
    const credit = qs.max > 0 ? Math.max(0, Math.min(1, qs.earned / qs.max)) : 0
    if (qs.status === 'unanswered') unansweredCount++
    if (isReading) {
      readingTotal++
      readingCorrect += credit
    } else {
      sweTotal++
      sweCorrect += credit
    }
  })

  if (sweTotal === 0 || readingTotal === 0) {
    // Fallback if a custom tryout didn't have both sections cleanly labeled
    const split = Math.max(1, Math.round((perQuestion.length * 40) / 90))
    sweTotal = split
    readingTotal = Math.max(1, perQuestion.length - split)
    sweCorrect = perQuestion
      .slice(0, split)
      .reduce((acc, qs) => acc + (qs.max > 0 ? qs.earned / qs.max : 0), 0)
    readingCorrect = perQuestion
      .slice(split)
      .reduce((acc, qs) => acc + (qs.max > 0 ? qs.earned / qs.max : 0), 0)
  }

  const sweScaled = scaleSweRaw(sweCorrect, sweTotal)
  const readingScaled = scaleReadingRaw(readingCorrect, readingTotal)
  const projectedTotal = projectToeflItpScore(sweScaled, readingScaled)
  const answeredCount = perQuestion.length - unansweredCount
  const isComplete = unansweredCount === 0 && perQuestion.length >= totalQuestions

  return {
    sweCorrect: Math.round(sweCorrect * 10) / 10,
    sweTotal,
    sweScaled,
    readingCorrect: Math.round(readingCorrect * 10) / 10,
    readingTotal,
    readingScaled,
    projectedTotal,
    cefr: cefrFromToeflScore(projectedTotal),
    answeredCount,
    totalQuestions,
    unansweredCount,
    isComplete,
  }
}

export function isEnglishTryout(course?: string | null, section?: string | null): boolean {
  return (
    (course ?? '').toUpperCase() === 'ENGLISH' &&
    (section ?? '').toLowerCase() === 'tryout'
  )
}

const DIFFICULTY_WEIGHT: Record<Difficulty, number> = {
  easy: 0.75,
  medium: 1.0,
  hard: 1.35,
}

const RECENCY_WEIGHTS = [1.0, 0.82, 0.68, 0.56, 0.48, 0.42, 0.36, 0.32, 0.28, 0.25] as const

export const ENGLISH_SKILL_SECTIONS = [
  { id: 'grammar', label: 'Grammar', overallWeight: 0.08 },
  { id: 'tenses', label: 'Tenses', overallWeight: 0.08 },
  { id: 'structure-written', label: 'Structure & Written Expression', overallWeight: 0.2 },
  { id: 'reading', label: 'Reading', overallWeight: 0.22 },
  { id: 'vocabulary', label: 'Academic Vocabulary', overallWeight: 0.07 },
  { id: 'writing', label: 'Academic Writing', overallWeight: 0.07 },
  { id: 'tryout', label: 'Tryout TOEFL', overallWeight: 0.28 },
] as const

export interface EvaluatedAttemptRecord {
  attemptId: string
  packageId: string
  packageTitle: string
  section: string
  submittedAt: string
  rawAccuracy: number
  weightedIndex: number
  correctCount: number
  wrongOrPartialCount: number
  totalQuestions: number
  tryoutToefl: TryoutToeflScore | null
}

export interface SectionPerformanceSummary {
  sectionId: string
  label: string
  totalPackages: number
  eligibleAttemptCount: number
  distinctCompletedPackages: number
  excludedIncompleteCount: number
  excludedPendingCount: number
  rawAccuracy: number | null
  weightedIndex: number | null
  cefr: CefrInfo | null
  confidence: 'none' | 'low' | 'medium' | 'high'
  confidenceLabel: string
  bestTryoutToefl: number | null
  latestTryoutToefl: number | null
  recentEligible: EvaluatedAttemptRecord[]
}

export interface EnglishPerformanceReport {
  overallIndex: number | null
  overallCefr: CefrInfo | null
  projectedToefl: number | null
  projectedToeflSource: 'tryout' | 'sections' | null
  bestTryoutToefl: number | null
  totalEligibleAttempts: number
  totalExcludedIncomplete: number
  totalExcludedPending: number
  evaluatedSectionCount: number
  sections: SectionPerformanceSummary[]
}

function computeAttemptWeightedIndex(
  perQuestion: QuestionScore[],
  fallbackDifficulty: Difficulty,
): { rawAccuracy: number; weightedIndex: number; correctCount: number; wrongOrPartialCount: number } {
  let rawEarned = 0
  let rawMax = 0
  let wEarned = 0
  let wTotal = 0
  let correctCount = 0
  let wrongOrPartialCount = 0

  for (const qs of perQuestion) {
    const ratio = qs.max > 0 ? Math.max(0, Math.min(1, qs.earned / qs.max)) : 0
    rawEarned += qs.earned
    rawMax += qs.max
    const diff: Difficulty = qs.difficulty ?? fallbackDifficulty
    const w = DIFFICULTY_WEIGHT[diff] ?? 1.0
    wEarned += w * ratio
    wTotal += w
    if (qs.status === 'correct') correctCount++
    else wrongOrPartialCount++
  }

  const rawAccuracy = rawMax > 0 ? Math.round((rawEarned / rawMax) * 1000) / 10 : 0
  const weightedIndex = wTotal > 0 ? Math.round((wEarned / wTotal) * 1000) / 10 : rawAccuracy
  return { rawAccuracy, weightedIndex, correctCount, wrongOrPartialCount }
}

/**
 * Evaluates full ENGLISH proficiency across all 6 skill sections.
 * STRICT RULE: Only full, 100%-answered, completely graded (0 unanswered, 0 pending, non-retry)
 * submitted package attempts count toward CEFR & TOEFL levels.
 */
export function evaluateEnglishPerformance(
  packages: PackageSummary[],
  attempts: Attempt[],
): EnglishPerformanceReport {
  const pkgById = new Map<string, PackageSummary>()
  for (const p of packages) {
    if (p.course.toUpperCase() === 'ENGLISH') {
      pkgById.set(p.id, p)
    }
  }

  const englishSubmitted = attempts
    .filter((a) => a.course.toUpperCase() === 'ENGLISH' && a.status === 'SUBMITTED')
    .sort((a, b) => (b.submittedAt ?? b.updatedAt).localeCompare(a.submittedAt ?? a.updatedAt))

  let totalEligibleAttempts = 0
  let totalExcludedIncomplete = 0
  let totalExcludedPending = 0

  const sections: SectionPerformanceSummary[] = ENGLISH_SKILL_SECTIONS.map((sec) => {
    const secPkgs = packages.filter(
      (p) => p.course.toUpperCase() === 'ENGLISH' && p.section.toLowerCase() === sec.id,
    )
    const secAttempts = englishSubmitted.filter((a) => a.section.toLowerCase() === sec.id)

    const eligible: EvaluatedAttemptRecord[] = []
    let excludedIncomplete = 0
    let excludedPending = 0

    for (const att of secAttempts) {
      // Partial retry-wrong subsets are excluded from level estimation
      if (att.sourceAttemptId) {
        excludedIncomplete++
        continue
      }
      const pkg = pkgById.get(att.packageId)
      const perQ = att.scoreBreakdown?.perQuestion ?? []
      const scoredPerQ = perQ.filter((q) => q.type !== 'essay')
      const expectedTotal = pkg?.questionCount ?? att.questionOrder.length
      if (!perQ.length || !scoredPerQ.length || expectedTotal === 0 || perQ.length < expectedTotal) {
        excludedIncomplete++
        continue
      }
      const hasUnanswered = scoredPerQ.some((q) => q.status === 'unanswered')
      if (hasUnanswered) {
        excludedIncomplete++
        continue
      }
      const hasPending = scoredPerQ.some((q) => q.status === 'pending')
      if (hasPending) {
        excludedPending++
        continue
      }

      const metrics = computeAttemptWeightedIndex(scoredPerQ, pkg?.difficulty ?? 'hard')
      const tryoutToefl =
        sec.id === 'tryout' ? computeTryoutToeflScore(scoredPerQ, scoredPerQ.length) : null

      eligible.push({
        attemptId: att.id,
        packageId: att.packageId,
        packageTitle: pkg?.title ?? att.packageId,
        section: sec.id,
        submittedAt: att.submittedAt ?? att.updatedAt,
        rawAccuracy: metrics.rawAccuracy,
        weightedIndex: metrics.weightedIndex,
        correctCount: metrics.correctCount,
        wrongOrPartialCount: metrics.wrongOrPartialCount,
        totalQuestions: scoredPerQ.length,
        tryoutToefl,
      })
    }

    totalEligibleAttempts += eligible.length
    totalExcludedIncomplete += excludedIncomplete
    totalExcludedPending += excludedPending

    const distinctPkgs = new Set(eligible.map((e) => e.packageId)).size
    const topRecent = eligible.slice(0, RECENCY_WEIGHTS.length)

    let rawAccuracy: number | null = null
    let weightedIndex: number | null = null
    if (topRecent.length > 0) {
      let wSum = 0
      let rawSum = 0
      let idxSum = 0
      topRecent.forEach((rec, i) => {
        const rw = RECENCY_WEIGHTS[i] ?? 0.25
        wSum += rw
        rawSum += rw * rec.rawAccuracy
        idxSum += rw * rec.weightedIndex
      })
      rawAccuracy = Math.round((rawSum / wSum) * 10) / 10
      weightedIndex = Math.round((idxSum / wSum) * 10) / 10
    }

    const tryoutScores = eligible
      .map((e) => e.tryoutToefl?.projectedTotal ?? null)
      .filter((v): v is number => v !== null)
    const bestTryoutToefl = tryoutScores.length ? Math.max(...tryoutScores) : null
    const latestTryoutToefl = tryoutScores.length ? tryoutScores[0]! : null

    // For Tryout section, align CEFR with official ETS TOEFL ITP scale of recent completed tryouts
    let cefr: CefrInfo | null = null
    if (sec.id === 'tryout' && tryoutScores.length > 0) {
      let wSum = 0
      let scSum = 0
      tryoutScores.slice(0, RECENCY_WEIGHTS.length).forEach((sc, i) => {
        const rw = RECENCY_WEIGHTS[i] ?? 0.25
        wSum += rw
        scSum += rw * sc
      })
      cefr = cefrFromToeflScore(Math.round(scSum / wSum))
    } else if (weightedIndex !== null) {
      cefr = cefrFromProficiencyIndex(weightedIndex)
    }

    const confidence =
      distinctPkgs === 0 ? 'none' : distinctPkgs === 1 ? 'low' : distinctPkgs <= 3 ? 'medium' : 'high'
    const confidenceLabel =
      confidence === 'none'
        ? 'No full pack completed yet'
        : confidence === 'low'
          ? 'Low confidence (1 pack)'
          : confidence === 'medium'
            ? `Moderate confidence (${distinctPkgs} packs)`
            : `High confidence (${distinctPkgs} packs)`

    return {
      sectionId: sec.id,
      label: sec.label,
      totalPackages: secPkgs.length,
      eligibleAttemptCount: eligible.length,
      distinctCompletedPackages: distinctPkgs,
      excludedIncompleteCount: excludedIncomplete,
      excludedPendingCount: excludedPending,
      rawAccuracy,
      weightedIndex,
      cefr,
      confidence,
      confidenceLabel,
      bestTryoutToefl,
      latestTryoutToefl,
      recentEligible: eligible.slice(0, 6),
    }
  })

  // Overall weighted composite across all evaluated sections
  let overallW = 0
  let overallSum = 0
  let evaluatedSectionCount = 0
  for (const sec of sections) {
    if (sec.weightedIndex === null) continue
    const meta = ENGLISH_SKILL_SECTIONS.find((s) => s.id === sec.sectionId)
    const w = meta?.overallWeight ?? 0.1
    overallW += w
    overallSum += w * sec.weightedIndex
    evaluatedSectionCount++
  }

  const overallIndex = overallW > 0 ? Math.round((overallSum / overallW) * 10) / 10 : null
  const overallCefr = overallIndex !== null ? cefrFromProficiencyIndex(overallIndex) : null

  // Projected TOEFL ITP score: prefer completed Tryouts; else estimate from SWE + Reading
  const tryoutSec = sections.find((s) => s.sectionId === 'tryout')
  const sweSec = sections.find((s) => s.sectionId === 'structure-written')
  const readingSec = sections.find((s) => s.sectionId === 'reading')

  let projectedToefl: number | null = null
  let projectedToeflSource: 'tryout' | 'sections' | null = null
  const bestTryoutToefl = tryoutSec?.bestTryoutToefl ?? null

  if (tryoutSec && tryoutSec.recentEligible.length > 0) {
    const scores = tryoutSec.recentEligible
      .map((r) => r.tryoutToefl?.projectedTotal ?? null)
      .filter((v): v is number => v !== null)
    if (scores.length > 0) {
      let wSum = 0
      let scSum = 0
      scores.forEach((sc, i) => {
        const rw = RECENCY_WEIGHTS[i] ?? 0.25
        wSum += rw
        scSum += rw * sc
      })
      projectedToefl = Math.round(scSum / wSum)
      projectedToeflSource = 'tryout'
    }
  } else if (sweSec?.rawAccuracy !== null && sweSec?.rawAccuracy !== undefined && readingSec?.rawAccuracy !== null && readingSec?.rawAccuracy !== undefined) {
    const estSwe = scaleSweRaw((sweSec.rawAccuracy / 100) * 40, 40)
    const estRead = scaleReadingRaw((readingSec.rawAccuracy / 100) * 50, 50)
    projectedToefl = projectToeflItpScore(estSwe, estRead)
    projectedToeflSource = 'sections'
  }

  return {
    overallIndex,
    overallCefr,
    projectedToefl,
    projectedToeflSource,
    bestTryoutToefl,
    totalEligibleAttempts,
    totalExcludedIncomplete,
    totalExcludedPending,
    evaluatedSectionCount,
    sections,
  }
}

export function computeTryoutScoreForAttempt(
  attempt: Attempt,
  pkg?: PackageDetail | PackageSummary | null,
): TryoutToeflScore | null {
  if (!isEnglishTryout(attempt.course, attempt.section)) return null
  if (attempt.status !== 'SUBMITTED' || !attempt.scoreBreakdown?.perQuestion?.length) return null
  const expected = pkg
    ? 'questions' in pkg
      ? pkg.questions.length
      : pkg.questionCount
    : attempt.questionOrder.length
  return computeTryoutToeflScore(attempt.scoreBreakdown.perQuestion, expected)
}
