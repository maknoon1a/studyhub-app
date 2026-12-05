<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  BookOpen,
  Check,
  CheckCircle2,
  Download,
  Flag,
  HelpCircle,
  ListChecks,
  NotebookPen,
  RotateCcw,
  SearchX,
  ThumbsDown,
  ThumbsUp,
  X,
} from 'lucide-vue-next'
import { studyHubApi } from '@/api/studyHub'
import type { Attempt, QuestionScore, SelfGradeValue } from '@/schemas/attempt.schema'
import type { PackageDetail } from '@/schemas/package.schema'
import {
  DIFFICULTY_LABEL,
  QUESTION_TYPE_LABEL,
  type MultipleChoice,
  type Question,
  type QuestionType,
} from '@/schemas/question.schema'
import { asEssayAnswer, asFigAnswer, asMcAnswer, asTfAnswer, gradeAttempt, isOptionalEssay } from '@/domain/grading'
import { computeTryoutToeflScore, isEnglishTryout } from '@/domain/toeflScoring'
import { useCoursesStore } from '@/stores/courses'
import { useBreadcrumb } from '@/composables/useBreadcrumb'
import { useToast } from '@/composables/useToast'
import { parseApiError } from '@/utils/apiError'
import { angka, durasi, persen, tanggalJam } from '@/utils/format'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import SelectField from '@/components/ui/SelectField.vue'
import StatCard from '@/components/ui/StatCard.vue'
import RichContent from '@/components/content/RichContent.vue'
import MediaViewer from '@/components/content/MediaViewer.vue'
import FillInGroupReview from '@/components/quiz/FillInGroupReview.vue'
import PdfExportModal from '@/components/quiz/PdfExportModal.vue'

type StatusFilter = 'all' | 'incorrect' | 'flagged' | 'pending'

const route = useRoute()
const router = useRouter()
const breadcrumb = useBreadcrumb()
const toast = useToast()
const coursesStore = useCoursesStore()

const attemptId = computed(() => String(route.params.attemptId))

const loading = ref(true)
const error = ref('')
const attempt = ref<Attempt | null>(null)
const pkg = ref<PackageDetail | null>(null)
const selfGrades = ref<Record<string, SelfGradeValue>>({})
const savingSelfGradeId = ref<string | null>(null)
const retryingWrong = ref(false)
const pdfModalOpen = ref(false)

const statusFilter = ref<StatusFilter>('all')
const typeFilter = ref<string>('')

const TYPE_OPTIONS = [
  { value: 'fill_in_group', label: QUESTION_TYPE_LABEL.fill_in_group },
  { value: 'multiple_choice', label: QUESTION_TYPE_LABEL.multiple_choice },
  { value: 'true_false', label: QUESTION_TYPE_LABEL.true_false },
  { value: 'essay', label: QUESTION_TYPE_LABEL.essay },
]

async function load() {
  loading.value = true
  error.value = ''
  try {
    const att = await studyHubApi.getAttempt(attemptId.value)
    if (att.status === 'IN_PROGRESS') {
      await router.replace({ name: 'take', params: { attemptId: att.id } })
      return
    }
    const p = await studyHubApi.getPackage(att.packageId)
    attempt.value = att
    pkg.value = p
    selfGrades.value = { ...att.selfGrades }

    const course = coursesStore.findCourse(att.course)
    const prepTo = course
      ? { name: 'section-detail', params: { course: course.slug, section: att.section, packageId: att.packageId } }
      : { name: 'dashboard' }

    document.title = `Results: ${p.title} · Study Hub`
    breadcrumb.set([
      { label: att.course },
      {
        label: coursesStore.sectionLabel(att.course, att.section),
        to: course ? { name: 'section', params: { course: course.slug, section: att.section } } : undefined,
      },
      { label: p.title, to: prepTo },
      { label: 'Results & Review' },
    ])
  } catch (e) {
    error.value = parseApiError(e, 'Failed to load attempt results.').message
  } finally {
    loading.value = false
  }
}

onMounted(load)
watch(attemptId, load)

const orderedQuestions = computed<Question[]>(() => {
  if (!pkg.value || !attempt.value) return []
  const byId = new Map(pkg.value.questions.map((q) => [q.id, q]))
  const list = attempt.value.questionOrder
    .map((id) => byId.get(id))
    .filter((q): q is Question => !!q)
  return list.length ? list : pkg.value.questions
})

const liveGraded = computed(() => {
  if (!attempt.value) return null
  return gradeAttempt(orderedQuestions.value, attempt.value.answers ?? {}, selfGrades.value)
})

const scoreById = computed(() => {
  const map = new Map<string, QuestionScore>()
  for (const qs of liveGraded.value?.breakdown.perQuestion ?? []) {
    map.set(qs.questionId, qs)
  }
  return map
})

const pct = computed(() => {
  const g = liveGraded.value
  if (!g || !g.scoreMax) return 0
  return (g.scoreEarned / g.scoreMax) * 100
})

const tryoutToefl = computed(() => {
  if (!attempt.value || !pkg.value || !liveGraded.value) return null
  if (!isEnglishTryout(attempt.value.course, attempt.value.section)) return null
  return computeTryoutToeflScore(liveGraded.value.breakdown.perQuestion, pkg.value.questions.length)
})

const prepRoute = computed(() => {
  if (!attempt.value) return { name: 'dashboard' }
  const course = coursesStore.findCourse(attempt.value.course)
  return course
    ? {
        name: 'section-detail',
        params: { course: course.slug, section: attempt.value.section, packageId: attempt.value.packageId },
      }
    : { name: 'dashboard' }
})

const hasAutoGraded = computed(() => orderedQuestions.value.some((q) => q.type !== 'essay'))

const questionById = computed(() => new Map(orderedQuestions.value.map((q) => [q.id, q])))

function isOptionalQuestion(q: Question | undefined): boolean {
  return !!q && isOptionalEssay(q, hasAutoGraded.value)
}

const scoredQuestions = computed(() =>
  orderedQuestions.value.filter((q) => !isOptionalQuestion(q)),
)

const optionalEssayCount = computed(() =>
  orderedQuestions.value.filter((q) => isOptionalQuestion(q)).length,
)

const scoredEssayCount = computed(() =>
  orderedQuestions.value.filter((q) => q.type === 'essay' && !isOptionalQuestion(q)).length,
)

const hasTrueFalse = computed(() => orderedQuestions.value.some((q) => q.type === 'true_false'))

const statusCounts = computed(() => {
  const counts = { correct: 0, partial: 0, wrong: 0, unanswered: 0, pending: 0 }
  for (const qs of liveGraded.value?.breakdown.perQuestion ?? []) {
    if (isOptionalQuestion(questionById.value.get(qs.questionId))) continue
    counts[qs.status]++
  }
  return counts
})

function isSelfGradeItem(q: Question): boolean {
  if (q.type === 'essay') return true
  if (q.type === 'true_false') {
    const ans = asTfAnswer(attempt.value?.answers?.[q.id])
    return q.correctAnswer === false || ans.value === false || ans.reason.trim().length > 0
  }
  return false
}

function isSelfGradeUnreviewed(q: Question): boolean {
  if (!isSelfGradeItem(q)) return false
  if (q.type === 'essay') {
    const ans = asEssayAnswer(attempt.value?.answers?.[q.id])
    return ans.text.trim().length > 0 && selfGrades.value[q.id] === undefined
  }
  if (q.type === 'true_false') {
    const ans = asTfAnswer(attempt.value?.answers?.[q.id])
    return (ans.value === false || ans.reason.trim().length > 0) && selfGrades.value[q.id] === undefined
  }
  return false
}

const selfGradeItemsCount = computed(
  () => orderedQuestions.value.filter((q) => isSelfGradeItem(q)).length,
)

const selfGradeUnreviewedCount = computed(
  () => orderedQuestions.value.filter((q) => isSelfGradeUnreviewed(q)).length,
)

const flaggedSet = computed(() => new Set(attempt.value?.flags ?? []))

const incorrectQuestionIds = computed(() =>
  (liveGraded.value?.breakdown.perQuestion ?? [])
    .filter((qs) => !isOptionalQuestion(questionById.value.get(qs.questionId)) && qs.status !== 'correct')
    .map((qs) => qs.questionId),
)

const typeBreakdownList = computed(() => {
  const perType = liveGraded.value?.breakdown.perType ?? {}
  const order: QuestionType[] = ['fill_in_group', 'multiple_choice', 'true_false', 'essay']
  return order
    .filter((t) => perType[t] && perType[t]!.max > 0)
    .map((t) => {
      const b = perType[t]!
      return {
        key: t,
        label: QUESTION_TYPE_LABEL[t],
        earned: b.earned,
        max: b.max,
        pct: b.max > 0 ? (b.earned / b.max) * 100 : 0,
      }
    })
})

const topicBreakdownList = computed(() => {
  const perTopic = liveGraded.value?.breakdown.perTopic ?? {}
  return Object.entries(perTopic)
    .filter(([, b]) => b.max > 0)
    .map(([topic, b]) => ({
      topic,
      earned: b.earned,
      max: b.max,
      pct: b.max > 0 ? (b.earned / b.max) * 100 : 0,
    }))
    .sort((a, b) => a.pct - b.pct)
})

const reviewItems = computed(() =>
  orderedQuestions.value.map((question, idx) => {
    const score = scoreById.value.get(question.id)
    return {
      index: idx,
      question,
      score,
      flagged: flaggedSet.value.has(question.id),
      scratchpad: (attempt.value?.scratchpad?.[question.id] ?? '').trim(),
    }
  }),
)

const filteredItems = computed(() =>
  reviewItems.value.filter((item) => {
    if (typeFilter.value && item.question.type !== typeFilter.value) return false
    if (statusFilter.value === 'incorrect') {
      return !isOptionalQuestion(item.question) && item.score?.status !== 'correct'
    }
    if (statusFilter.value === 'flagged') {
      return item.flagged
    }
    if (statusFilter.value === 'pending') {
      return isSelfGradeItem(item.question)
    }
    return true
  }),
)

function statusMeta(status: QuestionScore['status'] | undefined) {
  switch (status) {
    case 'correct':
      return { tone: 'success' as const, label: 'Correct' }
    case 'partial':
      return { tone: 'warning' as const, label: 'Partial' }
    case 'pending':
      return { tone: 'warning' as const, label: 'Needs self-grade' }
    case 'unanswered':
      return { tone: 'neutral' as const, label: 'Unanswered' }
    default:
      return { tone: 'error' as const, label: 'Incorrect' }
  }
}

function orderedMcOptions(q: MultipleChoice) {
  const order = attempt.value?.optionOrders?.[q.id]
  if (!order?.length) return q.options
  const byId = new Map(q.options.map((o) => [o.id, o]))
  const list = order.map((id) => byId.get(id)).filter((o): o is NonNullable<typeof o> => !!o)
  return list.length === q.options.length ? list : q.options
}

function barTone(valuePct: number): string {
  if (valuePct >= 80) return 'bar--good'
  if (valuePct >= 60) return 'bar--mid'
  return 'bar--low'
}

async function setSelfGrade(questionId: string, value: SelfGradeValue) {
  if (!attempt.value || savingSelfGradeId.value) return
  const prev = { ...selfGrades.value }
  const next = { ...selfGrades.value, [questionId]: value }
  selfGrades.value = next
  savingSelfGradeId.value = questionId

  const recalculated = gradeAttempt(orderedQuestions.value, attempt.value.answers ?? {}, next)
  try {
    const updated = await studyHubApi.updateSelfGrade(attempt.value.id, {
      selfGrades: next,
      scoreEarned: recalculated.scoreEarned,
      scoreMax: recalculated.scoreMax,
      scoreBreakdown: recalculated.breakdown,
    })
    attempt.value = updated
    selfGrades.value = { ...(updated.selfGrades ?? next) }
    if (typeof value === 'boolean') {
      toast.success(
        value
          ? 'Reason self-grade saved (Matches — does not affect total score).'
          : 'Reason self-grade saved (Needs review — does not affect total score).',
      )
    } else {
      const targetQ = questionById.value.get(questionId)
      if (isOptionalQuestion(targetQ)) {
        toast.success(
          `Essay self-grade saved (${Math.round(value * 100)}% — optional, excluded from total score).`,
        )
      } else {
        toast.success(`Essay self-grade saved (${Math.round(value * 100)}% — total score updated).`)
      }
    }
  } catch (e) {
    selfGrades.value = prev
    toast.error(parseApiError(e, 'Failed to save self-grade.').message)
  } finally {
    savingSelfGradeId.value = null
  }
}

async function retryWrongOnly() {
  if (!attempt.value || !pkg.value || incorrectQuestionIds.value.length === 0 || retryingWrong.value) {
    return
  }
  retryingWrong.value = true
  try {
    const allowedSet = new Set(incorrectQuestionIds.value)
    const optionOrders: Record<string, string[]> = {}
    for (const q of pkg.value.questions) {
      if (allowedSet.has(q.id) && q.type === 'multiple_choice') {
        optionOrders[q.id] = attempt.value.optionOrders?.[q.id] ?? q.options.map((o) => o.id)
      }
    }
    const created = await studyHubApi.createAttempt({
      packageId: pkg.value.id,
      sourceAttemptId: attempt.value.id,
      questionOrder: incorrectQuestionIds.value,
      optionOrders,
      config: attempt.value.config,
      timerMinutes: attempt.value.config.timerMinutes,
    })
    toast.success(`Starting retry session for ${incorrectQuestionIds.value.length} missed questions.`)
    await router.push({ name: 'take', params: { attemptId: created.id } })
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to start retry session.').message)
  } finally {
    retryingWrong.value = false
  }
}

function resetFilters() {
  statusFilter.value = 'all'
  typeFilter.value = ''
}
</script>

<template>
  <LoadingState v-if="loading" label="Loading results and review…" />

  <AppAlert v-else-if="error" tone="error" title="Could not display results">
    <p>{{ error }}</p>
    <AppButton class="retry" variant="secondary" size="sm" @click="load">Try again</AppButton>
  </AppAlert>

  <template v-else-if="attempt && pkg && liveGraded">
    <PageHeader
      :title="`Results — ${pkg.title}`"
      :subtitle="`${tanggalJam(attempt.submittedAt ?? attempt.updatedAt)}${attempt.sourceAttemptId ? ' · Retry missed questions' : ''}`"
    >
      <template #actions>
        <AppButton variant="secondary" :icon="Download" @click="pdfModalOpen = true">
          PDF
        </AppButton>
        <AppButton variant="secondary" :to="prepRoute">Retake Full</AppButton>
        <AppButton
          v-if="incorrectQuestionIds.length > 0"
          :icon="RotateCcw"
          :loading="retryingWrong"
          loading-text="Preparing…"
          @click="retryWrongOnly"
        >
          Retry Missed ({{ incorrectQuestionIds.length }})
        </AppButton>
      </template>
    </PageHeader>

    <AppAlert
      v-if="selfGradeItemsCount > 0"
      :tone="selfGradeUnreviewedCount > 0 ? 'warning' : 'info'"
      :title="
        selfGradeUnreviewedCount > 0
          ? `${selfGradeUnreviewedCount} item(s) ready for self-grade`
          : 'Self-grade review notes'
      "
    >
      <p>
        <template v-if="scoredEssayCount > 0">
          This exam includes <strong>{{ scoredEssayCount }} scored essay question{{ scoredEssayCount === 1 ? '' : 's' }}</strong> that count toward your final score. Self-grade your responses against the official rubric below to update your score.
        </template>
        <template v-else-if="hasTrueFalse && optionalEssayCount > 0">
          True/False scoring counts your <strong>True/False choice only</strong> (written reasons are not auto-graded), and
          <strong>{{ optionalEssayCount }} essay question{{ optionalEssayCount === 1 ? '' : 's' }}</strong> are optional and excluded from your total score. Review and self-grade both below.
        </template>
        <template v-else-if="hasTrueFalse">
          True/False scoring counts your <strong>True/False choice only</strong> (written reasons are not auto-graded). Compare and self-grade your reasons against the reference answers below.
        </template>
        <template v-else>
          <strong>{{ optionalEssayCount }} essay question{{ optionalEssayCount === 1 ? '' : 's' }}</strong> are optional and excluded from your total score. You can still self-grade your responses against the rubric below.
        </template>
      </p>
      <div class="alert-action">
        <AppButton size="sm" variant="secondary" @click="statusFilter = 'pending'">
          Show self-grade items ({{ selfGradeItemsCount }})
        </AppButton>
      </div>
    </AppAlert>

    <!-- Official TOEFL ITP Projected Score Card (ENGLISH Tryouts) -->
    <section v-if="tryoutToefl" class="panel toefl-card" aria-label="Projected TOEFL ITP score">
      <div class="toefl-card__hero">
        <div>
          <p class="toefl-card__eyebrow">Projected TOEFL ITP Score (Excluding Listening)</p>
          <div class="toefl-card__score-row">
            <strong class="toefl-card__score">{{ tryoutToefl.projectedTotal }}</strong>
            <span class="t-body-sm t-secondary">/ 677</span>
            <AppBadge :tone="tryoutToefl.cefr.tone" :label="tryoutToefl.cefr.shortLabel" />
            <AppBadge v-if="!tryoutToefl.isComplete" tone="warning" :label="`${tryoutToefl.unansweredCount} unanswered (excluded from level)`" />
          </div>
          <p class="t-caption t-secondary">
            ETS Level 1 Scale (310–677) · Projection formula without Listening:
            <code>round((({{ tryoutToefl.sweScaled }} + {{ tryoutToefl.readingScaled }}) / 2) × 10)</code>
          </p>
        </div>
        <div class="toefl-card__sections">
          <div class="toefl-sec">
            <span class="t-caption t-secondary">Sec. 2 · Structure &amp; Written Exp.</span>
            <strong>Scaled {{ tryoutToefl.sweScaled }} <span class="t-caption t-secondary">(20–68)</span></strong>
            <span class="t-caption t-secondary">{{ tryoutToefl.sweCorrect }}/{{ tryoutToefl.sweTotal }} correct</span>
          </div>
          <div class="toefl-sec">
            <span class="t-caption t-secondary">Sec. 3 · Reading Comprehension</span>
            <strong>Scaled {{ tryoutToefl.readingScaled }} <span class="t-caption t-secondary">(21–67)</span></strong>
            <span class="t-caption t-secondary">{{ tryoutToefl.readingCorrect }}/{{ tryoutToefl.readingTotal }} correct</span>
          </div>
        </div>
      </div>
    </section>

    <section class="stats-row" aria-label="Result summary">
      <StatCard
        label="Score"
        :value="`${angka(liveGraded.scoreEarned)} / ${angka(liveGraded.scoreMax)}`"
        :caption="
          optionalEssayCount > 0
            ? 'auto-graded points (essays excluded)'
            : statusCounts.pending > 0
              ? `${statusCounts.pending} essay pending self-grade`
              : 'points'
        "
      />
      <StatCard
        label="Percentage"
        :value="persen(pct)"
        :caption="pct >= 80 ? 'Excellent' : pct >= 60 ? 'Good' : 'Needs practice'"
      />
      <StatCard
        label="Duration"
        :value="durasi(attempt.elapsedSeconds)"
        :caption="attempt.config.timerMinutes ? `limit ${attempt.config.timerMinutes} min` : 'untimed'"
      />
      <StatCard
        label="Correct"
        :value="`${statusCounts.correct} / ${scoredQuestions.length}`"
        :caption="`${statusCounts.partial} partial · ${statusCounts.wrong + statusCounts.unanswered} incorrect${statusCounts.pending > 0 ? ` · ${statusCounts.pending} pending` : ''}${optionalEssayCount > 0 ? ` · ${optionalEssayCount} optional essay${optionalEssayCount === 1 ? '' : 's'}` : ''}`"
      />
    </section>

    <section class="breakdown-grid" aria-label="Score breakdown">
      <article class="panel breakdown">
        <h2 class="t-h4">
          <CheckCircle2 :size="18" :stroke-width="1.75" aria-hidden="true" />
          Breakdown by question type
        </h2>
        <ul class="bars">
          <li v-for="row in typeBreakdownList" :key="row.key" class="bar-item">
            <div class="bar-item__head">
              <span>{{ row.label }}</span>
              <strong>{{ angka(row.earned) }}/{{ angka(row.max) }} ({{ persen(row.pct) }})</strong>
            </div>
            <div class="bar-track" aria-hidden="true">
              <div class="bar-fill" :class="barTone(row.pct)" :style="{ width: `${Math.min(100, row.pct)}%` }" />
            </div>
          </li>
        </ul>
      </article>

      <article class="panel breakdown">
        <h2 class="t-h4">
          <ListChecks :size="18" :stroke-width="1.75" aria-hidden="true" />
          Breakdown by topic
        </h2>
        <p v-if="topicBreakdownList.length === 0" class="t-body-sm t-secondary">
          This package does not include per-question topic metadata.
        </p>
        <ul v-else class="bars">
          <li v-for="row in topicBreakdownList" :key="row.topic" class="bar-item">
            <div class="bar-item__head">
              <span>{{ row.topic }}</span>
              <strong>{{ angka(row.earned) }}/{{ angka(row.max) }} ({{ persen(row.pct) }})</strong>
            </div>
            <div class="bar-track" aria-hidden="true">
              <div class="bar-fill" :class="barTone(row.pct)" :style="{ width: `${Math.min(100, row.pct)}%` }" />
            </div>
          </li>
        </ul>
      </article>
    </section>

    <section class="panel review-filter" aria-label="Question review filters">
      <div class="filter-chips" role="group" aria-label="Filter by question status">
        <button
          type="button"
          class="chip"
          :class="{ 'chip--active': statusFilter === 'all' }"
          @click="statusFilter = 'all'"
        >
          All ({{ reviewItems.length }})
        </button>
        <button
          type="button"
          class="chip"
          :class="{ 'chip--active': statusFilter === 'incorrect' }"
          @click="statusFilter = 'incorrect'"
        >
          Incorrect / Partial ({{ incorrectQuestionIds.length }})
        </button>
        <button
          type="button"
          class="chip"
          :class="{ 'chip--active': statusFilter === 'flagged' }"
          @click="statusFilter = 'flagged'"
        >
          Flagged ({{ attempt.flags.length }})
        </button>
        <button
          v-if="selfGradeItemsCount > 0"
          type="button"
          class="chip chip--warn"
          :class="{ 'chip--active': statusFilter === 'pending' }"
          @click="statusFilter = 'pending'"
        >
          Self-Grade ({{ selfGradeItemsCount }})
        </button>
      </div>

      <div class="filter-type">
        <SelectField
          v-model="typeFilter"
          label="Question type"
          placeholder="All types"
          :options="TYPE_OPTIONS"
        />
      </div>
    </section>

    <section v-if="filteredItems.length === 0" class="panel">
      <EmptyState :icon="SearchX" title="No questions match this filter">
        Adjust the status or question type filter to view other questions.
        <template #action>
          <AppButton variant="secondary" @click="resetFilters">Show all questions</AppButton>
        </template>
      </EmptyState>
    </section>

    <div v-else class="review-list">
      <article
        v-for="item in filteredItems"
        :key="item.question.id"
        class="panel rev-card"
        :class="`rev-card--${item.score?.status ?? 'wrong'}`"
      >
        <header class="rev-card__head">
          <div class="rev-card__tags">
            <span class="rev-num">Question {{ item.index + 1 }}</span>
            <AppBadge
              v-if="isOptionalQuestion(item.question)"
              tone="neutral"
              label="Optional · Not in total score"
            />
            <AppBadge
              v-else
              :tone="statusMeta(item.score?.status).tone"
              :label="statusMeta(item.score?.status).label"
            />
            <AppBadge tone="info" :label="QUESTION_TYPE_LABEL[item.question.type]" />
            <AppBadge v-if="item.question.topic" tone="outline" :label="item.question.topic" />
            <AppBadge
              v-if="item.question.difficulty"
              tone="outline"
              :label="DIFFICULTY_LABEL[item.question.difficulty]"
            />
            <span v-if="item.flagged" class="flag-pill">
              <Flag :size="13" :stroke-width="2" aria-hidden="true" /> Flagged
            </span>
          </div>
          <strong v-if="isOptionalQuestion(item.question)" class="rev-points rev-points--opt">
            Self-grade only
          </strong>
          <strong v-else class="rev-points">
            {{ angka(item.score?.earned ?? 0) }} / {{ angka(item.question.points) }} pts
          </strong>
        </header>

        <div class="rev-card__stem">
          <RichContent :content="item.question.stem" />
          <MediaViewer
            v-for="(media, mIdx) in item.question.media ?? []"
            :key="mIdx"
            :media="media"
          />
        </div>

        <!-- Multiple Choice Review -->
        <div v-if="item.question.type === 'multiple_choice'" class="mc-rev">
          <p v-if="item.question.correctOptionIds.length > 1" class="t-caption t-secondary">
            {{ item.question.correctOptionIds.length }} correct answers
          </p>
          <ul class="mc-rev__list">
            <li
              v-for="opt in orderedMcOptions(item.question)"
              :key="opt.id"
              class="mc-opt"
              :class="{
                'mc-opt--hit':
                  asMcAnswer(attempt.answers[item.question.id]).optionIds.includes(opt.id) &&
                  item.question.correctOptionIds.includes(opt.id),
                'mc-opt--miss':
                  asMcAnswer(attempt.answers[item.question.id]).optionIds.includes(opt.id) &&
                  !item.question.correctOptionIds.includes(opt.id),
                'mc-opt--key':
                  !asMcAnswer(attempt.answers[item.question.id]).optionIds.includes(opt.id) &&
                  item.question.correctOptionIds.includes(opt.id),
              }"
            >
              <span class="mc-opt__icon" aria-hidden="true">
                <Check
                  v-if="item.question.correctOptionIds.includes(opt.id)"
                  :size="16"
                  :stroke-width="2.5"
                />
                <X
                  v-else-if="asMcAnswer(attempt.answers[item.question.id]).optionIds.includes(opt.id)"
                  :size="16"
                  :stroke-width="2.5"
                />
                <span v-else class="mc-opt__dot" />
              </span>
              <div class="mc-opt__body">
                <RichContent :content="opt.text" inline />
                <MediaViewer v-if="opt.media" :media="opt.media" />
              </div>
              <span
                v-if="
                  asMcAnswer(attempt.answers[item.question.id]).optionIds.includes(opt.id) &&
                  item.question.correctOptionIds.includes(opt.id)
                "
                class="mc-opt__tag mc-opt__tag--ok"
              >
                Your choice · Correct
              </span>
              <span
                v-else-if="asMcAnswer(attempt.answers[item.question.id]).optionIds.includes(opt.id)"
                class="mc-opt__tag mc-opt__tag--bad"
              >
                Your choice · Incorrect
              </span>
              <span
                v-else-if="item.question.correctOptionIds.includes(opt.id)"
                class="mc-opt__tag mc-opt__tag--key"
              >
                Answer key
              </span>
            </li>
          </ul>
        </div>

        <!-- True/False Review + Side-by-Side Reason & Self-Grade -->
        <div v-else-if="item.question.type === 'true_false'" class="tf-rev">
          <div class="tf-rev__choices">
            <div class="tf-chip">
              <span class="t-caption t-secondary">Your answer</span>
              <strong>
                {{
                  asTfAnswer(attempt.answers[item.question.id]).value === null
                    ? 'Unanswered'
                    : asTfAnswer(attempt.answers[item.question.id]).value
                      ? 'True'
                      : 'False'
                }}
              </strong>
            </div>
            <div class="tf-chip tf-chip--key">
              <span class="t-caption t-secondary">Answer key</span>
              <strong>{{ item.question.correctAnswer ? 'True' : 'False' }}</strong>
            </div>
          </div>

          <div class="tf-compare">
            <div class="tf-box">
              <p class="tf-box__label">Your reason</p>
              <p v-if="asTfAnswer(attempt.answers[item.question.id]).reason.trim()" class="tf-box__text">
                {{ asTfAnswer(attempt.answers[item.question.id]).reason }}
              </p>
              <p v-else class="tf-box__empty">
                {{
                  asTfAnswer(attempt.answers[item.question.id]).value === true
                    ? 'No reason required when selecting True.'
                    : 'No reason provided.'
                }}
              </p>
            </div>
            <div class="tf-box tf-box--ref">
              <p class="tf-box__label">Reference reason</p>
              <RichContent :content="item.question.referenceReason" />
            </div>
          </div>

          <p class="t-caption t-secondary">
            Scored on True/False choice only — written reasons are not auto-graded. Self-grade your reason below for personal review.
          </p>

          <div
            v-if="
              item.question.correctAnswer === false ||
              asTfAnswer(attempt.answers[item.question.id]).value === false ||
              asTfAnswer(attempt.answers[item.question.id]).reason.trim()
            "
            class="self-grade"
          >
            <div class="self-grade__info">
              <HelpCircle :size="18" :stroke-width="2" aria-hidden="true" />
              <p class="t-label">Self-grade reason (review only — does not change total score)</p>
            </div>
            <div class="self-grade__btns">
              <button
                type="button"
                class="sg-btn sg-btn--yes"
                :class="{ 'sg-btn--active': selfGrades[item.question.id] === true }"
                :disabled="savingSelfGradeId === item.question.id"
                @click="setSelfGrade(item.question.id, true)"
              >
                <ThumbsUp :size="15" :stroke-width="2" aria-hidden="true" />
                Matches
              </button>
              <button
                type="button"
                class="sg-btn sg-btn--no"
                :class="{ 'sg-btn--active': selfGrades[item.question.id] === false }"
                :disabled="savingSelfGradeId === item.question.id"
                @click="setSelfGrade(item.question.id, false)"
              >
                <ThumbsDown :size="15" :stroke-width="2" aria-hidden="true" />
                Needs review
              </button>
            </div>
          </div>
        </div>

        <!-- Essay Review + Side-by-Side Reference & Self-Grade -->
        <div v-else-if="item.question.type === 'essay'" class="tf-rev">
          <div class="tf-compare">
            <div class="tf-box">
              <p class="tf-box__label">Your response</p>
              <p v-if="asEssayAnswer(attempt.answers[item.question.id]).text.trim()" class="tf-box__text essay-pre">
                {{ asEssayAnswer(attempt.answers[item.question.id]).text }}
              </p>
              <p v-else class="tf-box__empty">
                {{ isOptionalQuestion(item.question) ? 'Skipped (optional essay).' : 'Not answered (0 pts).' }}
              </p>
            </div>
            <div class="tf-box tf-box--ref">
              <p class="tf-box__label">Reference Answer / Rubric</p>
              <RichContent :content="item.question.referenceAnswer" />
              <ul v-if="item.question.rubricPoints?.length" class="rubric-list">
                <li v-for="(rp, rIdx) in item.question.rubricPoints" :key="rIdx">
                  <RichContent :content="rp" inline />
                </li>
              </ul>
            </div>
          </div>

          <div
            v-if="asEssayAnswer(attempt.answers[item.question.id]).text.trim()"
            class="self-grade"
          >
            <div class="self-grade__info">
              <HelpCircle :size="18" :stroke-width="2" aria-hidden="true" />
              <p class="t-label">
                {{
                  isOptionalQuestion(item.question)
                    ? 'Self-grade essay (optional — excluded from total score)'
                    : `Self-grade essay (counts toward total score · max ${angka(item.question.points)} pts)`
                }}
              </p>
            </div>
            <div class="self-grade__btns">
              <button
                type="button"
                class="sg-btn sg-btn--yes"
                :class="{ 'sg-btn--active': selfGrades[item.question.id] === 1 }"
                :disabled="savingSelfGradeId === item.question.id"
                @click="setSelfGrade(item.question.id, 1)"
              >
                Full (100%)
              </button>
              <button
                type="button"
                class="sg-btn sg-btn--mid"
                :class="{ 'sg-btn--active': selfGrades[item.question.id] === 0.75 }"
                :disabled="savingSelfGradeId === item.question.id"
                @click="setSelfGrade(item.question.id, 0.75)"
              >
                Strong (75%)
              </button>
              <button
                type="button"
                class="sg-btn sg-btn--mid"
                :class="{ 'sg-btn--active': selfGrades[item.question.id] === 0.5 }"
                :disabled="savingSelfGradeId === item.question.id"
                @click="setSelfGrade(item.question.id, 0.5)"
              >
                Partial (50%)
              </button>
              <button
                type="button"
                class="sg-btn sg-btn--no"
                :class="{ 'sg-btn--active': selfGrades[item.question.id] === 0 }"
                :disabled="savingSelfGradeId === item.question.id"
                @click="setSelfGrade(item.question.id, 0)"
              >
                None (0%)
              </button>
            </div>
          </div>
        </div>

        <!-- Fill-in-Group Review -->
        <FillInGroupReview
          v-else
          :question="item.question"
          :answer="asFigAnswer(attempt.answers[item.question.id])"
        />

        <!-- Explanation & Worked Steps -->
        <div
          v-if="item.question.explanation || (item.question.workedSteps && item.question.workedSteps.length)"
          class="explain-box"
        >
          <div v-if="item.question.explanation" class="explain-block">
            <p class="explain-block__title">
              <BookOpen :size="16" :stroke-width="1.75" aria-hidden="true" />
              Explanation
            </p>
            <RichContent :content="item.question.explanation" />
          </div>

          <div
            v-if="item.question.workedSteps && item.question.workedSteps.length"
            class="explain-block"
          >
            <p class="explain-block__title">Worked steps</p>
            <ol class="steps-list">
              <li v-for="(step, sIdx) in item.question.workedSteps" :key="sIdx">
                <RichContent :content="step" inline />
              </li>
            </ol>
          </div>
        </div>

        <!-- Saved scratchpad notes if any -->
        <details v-if="item.scratchpad" class="scratch-rev">
          <summary>
            <NotebookPen :size="15" :stroke-width="1.75" aria-hidden="true" />
            Scratchpad
          </summary>
          <pre>{{ item.scratchpad }}</pre>
        </details>
      </article>
    </div>

    <PdfExportModal
      v-model:open="pdfModalOpen"
      :package-id="pkg.id"
      :package-title="pkg.title"
      :attempt-id="attempt.id"
      default-mode="result"
    />
  </template>
</template>

<style scoped>
.alert-action {
  margin-top: var(--space-3);
}
.toefl-card {
  padding: var(--space-5) var(--space-6);
  border-left: 4px solid #d97706;
}
.toefl-card__hero {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-5);
}
.toefl-card__eyebrow {
  font-size: 12px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.05em;
  color: var(--text-secondary);
  margin-bottom: 4px;
}
.toefl-card__score-row {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin-bottom: 6px;
}
.toefl-card__score {
  font-size: 40px;
  line-height: 44px;
  font-weight: 800;
  letter-spacing: -0.03em;
  color: var(--text-primary);
}
.toefl-card__hero code {
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--bg-page);
  border: 1px solid var(--border-default);
}
.toefl-card__sections {
  display: grid;
  grid-template-columns: repeat(2, minmax(180px, 1fr));
  gap: var(--space-3);
}
.toefl-sec {
  display: flex;
  flex-direction: column;
  gap: 3px;
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  border: 1px solid var(--border-default);
}
.toefl-sec strong {
  font-size: 16px;
  color: var(--text-primary);
}
.stats-row {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: var(--space-4);
}
.breakdown-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
}
.breakdown {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-5) var(--space-6);
}
.breakdown h2 {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
}
.bars {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  margin: 0;
  padding: 0;
  list-style: none;
}
.bar-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.bar-item__head {
  display: flex;
  justify-content: space-between;
  gap: var(--space-2);
  font-size: 14px;
  line-height: 20px;
}
.bar-item__head strong {
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.bar-track {
  height: 8px;
  border-radius: var(--radius-full);
  background: var(--bg-sunken);
  overflow: hidden;
}
.bar-fill {
  height: 100%;
  border-radius: var(--radius-full);
  transition: width 240ms ease;
}
.bar--good {
  background: var(--success);
}
.bar--mid {
  background: var(--warning);
}
.bar--low {
  background: var(--error);
}
.review-filter {
  display: flex;
  align-items: flex-end;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-4);
  padding: var(--space-4) var(--space-5);
}
.filter-chips {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.filter-type {
  min-width: 220px;
}
.chip {
  min-height: 38px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-full);
  background: var(--bg-surface);
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}
.chip:hover {
  border-color: var(--action-primary);
  color: var(--action-primary);
}
.chip--warn {
  border-color: var(--warning);
  color: var(--warning);
  background: var(--warning-subtle);
}
.chip--active {
  background: var(--action-primary);
  border-color: var(--action-primary);
  color: var(--text-on-primary);
}
.chip--active:hover {
  color: var(--text-on-primary);
}
.review-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
}
.rev-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-6);
  border-left: 4px solid var(--border-default);
}
.rev-card--correct {
  border-left-color: var(--success);
}
.rev-card--partial,
.rev-card--pending {
  border-left-color: var(--warning);
}
.rev-card--wrong {
  border-left-color: var(--error);
}
.rev-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--divider);
}
.rev-card__tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.rev-num {
  font-size: 15px;
  font-weight: 700;
  color: var(--text-primary);
}
.flag-pill {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border-radius: var(--radius-full);
  background: var(--brand-merah-subtle);
  color: var(--brand-merah);
  font-size: 12px;
  font-weight: 600;
}
.rev-points {
  font-size: 15px;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.rev-card__stem {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}
.mc-rev {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.mc-rev__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin: 0;
  padding: 0;
  list-style: none;
}
.mc-opt {
  display: flex;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
}
.mc-opt--hit {
  border-color: var(--success);
  background: var(--success-subtle);
}
.mc-opt--miss {
  border-color: var(--error);
  background: var(--error-subtle);
}
.mc-opt--key {
  border-color: var(--success);
  border-style: dashed;
  background: var(--bg-page);
}
.mc-opt__icon {
  margin-top: 3px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 20px;
  height: 20px;
  flex: none;
}
.mc-opt--hit .mc-opt__icon,
.mc-opt--key .mc-opt__icon {
  color: var(--success);
}
.mc-opt--miss .mc-opt__icon {
  color: var(--error);
}
.mc-opt__dot {
  width: 8px;
  height: 8px;
  border-radius: 50%;
  background: var(--border-strong);
}
.mc-opt__body {
  flex: 1 1 auto;
  min-width: 0;
  font-size: 15px;
  line-height: 24px;
}
.mc-opt__tag {
  flex: none;
  padding: 2px 8px;
  border-radius: var(--radius-full);
  font-size: 12px;
  font-weight: 600;
  white-space: nowrap;
}
.mc-opt__tag--ok {
  background: var(--success);
  color: var(--text-on-primary);
}
.mc-opt__tag--bad {
  background: var(--error);
  color: var(--text-on-primary);
}
.mc-opt__tag--key {
  background: var(--success-subtle);
  color: var(--success);
  border: 1px solid var(--success);
}
.tf-rev {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}
.tf-rev__choices {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}
.tf-chip {
  display: flex;
  flex-direction: column;
  gap: 2px;
  padding: var(--space-3) var(--space-4);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.tf-chip--key {
  border-color: var(--action-primary);
  background: var(--action-primary-subtle);
}
.tf-compare {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}
.tf-box {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-4);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
}
.tf-box--ref {
  background: var(--bg-page);
  border-color: var(--border-strong);
}
.tf-box__label {
  font-size: 12px;
  font-weight: 700;
  letter-spacing: 0.3px;
  text-transform: uppercase;
  color: var(--text-secondary);
}
.tf-box__text {
  font-size: 15px;
  line-height: 24px;
  white-space: pre-wrap;
}
.tf-box__empty {
  font-size: 14px;
  color: var(--text-secondary);
  font-style: italic;
}
.self-grade {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-4);
  border: 1px solid var(--warning);
  border-radius: var(--radius-md);
  background: var(--warning-subtle);
}
.self-grade__info {
  display: flex;
  align-items: flex-start;
  gap: var(--space-2);
  flex: 1 1 260px;
}
.self-grade__info svg {
  flex: none;
  margin-top: 2px;
  color: var(--warning);
}
.self-grade__btns {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.sg-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 40px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}
.sg-btn--yes:hover,
.sg-btn--yes.sg-btn--active {
  background: var(--success);
  border-color: var(--success);
  color: var(--text-on-primary);
}
.sg-btn--mid:hover,
.sg-btn--mid.sg-btn--active {
  background: var(--warning);
  border-color: var(--warning);
  color: var(--text-on-primary);
}
.sg-btn--no:hover,
.sg-btn--no.sg-btn--active {
  background: var(--error);
  border-color: var(--error);
  color: var(--text-on-primary);
}
.rubric-list {
  margin: var(--space-2) 0 0;
  padding-left: var(--space-5);
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 13px;
  line-height: 20px;
  color: var(--text-secondary);
}
.explain-box {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-4) var(--space-5);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  border: 1px solid var(--divider);
}
.explain-block {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.explain-block__title {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  font-size: 14px;
  font-weight: 700;
  color: var(--action-primary);
}
.steps-list {
  margin: 0;
  padding-left: var(--space-5);
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  font-size: 15px;
  line-height: 24px;
}
.scratch-rev {
  padding: var(--space-3) var(--space-4);
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius-md);
  font-size: 14px;
}
.scratch-rev summary {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  font-weight: 600;
  color: var(--text-secondary);
}
.scratch-rev pre {
  margin: var(--space-2) 0 0;
  white-space: pre-wrap;
  font-family: ui-monospace, 'Cascadia Code', Consolas, monospace;
  font-size: 13px;
  line-height: 20px;
}
.bottom-hint {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  font-size: 13px;
  color: var(--warning);
}
.retry {
  margin-top: var(--space-3);
}
@media (max-width: 900px) {
  .breakdown-grid,
  .tf-compare {
    grid-template-columns: minmax(0, 1fr);
  }
}
@media (max-width: 640px) {
  .toefl-card {
    padding: var(--space-4);
  }
  .toefl-card__sections {
    grid-template-columns: 1fr;
    width: 100%;
  }
  .stats-row {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: var(--space-3);
  }
  .breakdown,
  .rev-card {
    padding: var(--space-4);
  }
  .review-filter {
    padding: var(--space-4);
    flex-direction: column;
    align-items: stretch;
  }
  .filter-type {
    min-width: 0;
  }
  .mc-opt {
    flex-wrap: wrap;
    padding: var(--space-3);
  }
  .self-grade__btns {
    width: 100%;
  }
  .sg-btn {
    flex: 1 1 0;
    justify-content: center;
  }
}
</style>
