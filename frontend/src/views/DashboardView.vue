<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  ArrowRight,
  CalendarClock,
  ChevronRight,
  Clock,
  MapPin,
  Pencil,
  Plus,
  RotateCcw,
  Target,
  Trash2,
  TrendingDown,
} from 'lucide-vue-next'
import { studyHubApi, type DashboardData, type ExamDateItem } from '@/api/studyHub'
import type { PackageSummary } from '@/schemas/package.schema'
import { useCoursesStore } from '@/stores/courses'
import { useToast } from '@/composables/useToast'
import { parseApiError } from '@/utils/apiError'
import { angka, durasi, persen, tanggal, tanggalJam } from '@/utils/format'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppModal from '@/components/ui/AppModal.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import SelectField from '@/components/ui/SelectField.vue'
import StatCard from '@/components/ui/StatCard.vue'
import TextField from '@/components/ui/TextField.vue'

const toast = useToast()
const coursesStore = useCoursesStore()

const loading = ref(true)
const error = ref('')
const dashboard = ref<DashboardData | null>(null)
const packages = ref<PackageSummary[]>([])

const examModalOpen = ref(false)
const savingDates = ref(false)
const resetContinueModalOpen = ref(false)
const resettingContinue = ref(false)
const EXAM_TYPE_OPTIONS = [
  { value: 'Final Exam', label: 'Final Exam (UAS)' },
  { value: 'Midterm', label: 'Midterm (UTS)' },
  { value: 'Quiz', label: 'Quiz' },
  { value: 'Lab Exam', label: 'Lab / Practical' },
  { value: 'Presentation', label: 'Presentation / Demo' },
  { value: 'Exam', label: 'Other Exam' },
]

const draftDates = ref<ExamDateItem[]>([])
const newExam = reactive({
  course: '',
  examType: 'Final Exam',
  label: '',
  date: '',
  time: '',
  note: '',
})

const COURSE_OPTIONS = computed(() =>
  coursesStore.activeCourses.map((c) => ({ value: c.code, label: `${c.code} — ${c.name}` })),
)

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [, dash, pkgList] = await Promise.all([
      coursesStore.load(),
      studyHubApi.getDashboard(),
      studyHubApi.listPackages(),
    ])
    dashboard.value = dash
    packages.value = pkgList
  } catch (e) {
    error.value = parseApiError(e, 'Failed to load dashboard overview.').message
  } finally {
    loading.value = false
  }
}

onMounted(load)

function courseSlug(code: string): string {
  return coursesStore.findCourse(code)?.slug ?? code.toLowerCase()
}

function daysUntil(isoDate: string): number {
  const today = new Date()
  today.setHours(0, 0, 0, 0)
  const target = new Date(`${isoDate}T00:00:00`)
  return Math.round((target.getTime() - today.getTime()) / 86_400_000)
}

function parseExamDateParts(isoDate: string) {
  const dt = new Date(`${isoDate}T00:00:00`)
  if (Number.isNaN(dt.getTime())) {
    return { month: '—', day: '—', weekday: '' }
  }
  return {
    month: dt.toLocaleDateString('en-US', { month: 'short' }).toUpperCase(),
    day: String(dt.getDate()),
    weekday: dt.toLocaleDateString('en-US', { weekday: 'short' }),
  }
}

function countdownMeta(isoDate: string) {
  const diff = daysUntil(isoDate)
  if (diff < 0) return { label: `${Math.abs(diff)}d ago`, urgency: 'past' as const }
  if (diff === 0) return { label: 'Today', urgency: 'urgent' as const }
  if (diff <= 3) return { label: `D-${diff}`, urgency: 'urgent' as const }
  if (diff <= 7) return { label: `D-${diff}`, urgency: 'soon' as const }
  return { label: `D-${diff}`, urgency: 'upcoming' as const }
}

function examSubtag(item: ExamDateItem): string {
  const lower = item.label.toLowerCase()
  const parts: string[] = []
  if (item.course && !lower.includes(item.course.toLowerCase())) {
    parts.push(item.course)
  }
  const type = item.examType?.trim()
  if (type && !lower.includes(type.toLowerCase())) {
    parts.push(type)
  }
  return parts.join(' · ')
}

const examCountdowns = computed(() =>
  (dashboard.value?.examDates ?? []).map((item) => ({
    ...item,
    dateParts: parseExamDateParts(item.date),
    subtag: examSubtag(item),
    meta: countdownMeta(item.date),
  })),
)

const courseRows = computed(() =>
  coursesStore.activeCourses.map((course) => {
    const sections = course.sections
      .filter((section) => !(course.code.toUpperCase() === 'ENGLISH' && section.id.toLowerCase() === 'performance'))
      .map((section) => {
        const list = packages.value.filter((p) => p.course === course.code && p.section === section.id)
        const done = list.filter((p) => p.attemptCount > 0).length
        const scored = list.filter((p) => p.bestScorePercent !== null)
        const avgBest =
          scored.length > 0
            ? scored.reduce((s, p) => s + (p.bestScorePercent ?? 0), 0) / scored.length
            : null
        return {
          section,
          total: list.length,
          done,
          avgBest,
          pct: list.length ? Math.round((done / list.length) * 100) : 0,
        }
      })
    const totalPackages = sections.reduce((sum, s) => sum + s.total, 0)
    const attemptedPackages = sections.reduce((sum, s) => sum + s.done, 0)
    const overallPct = totalPackages > 0 ? Math.round((attemptedPackages / totalPackages) * 100) : 0
    return {
      course,
      sections,
      totalPackages,
      attemptedPackages,
      overallPct,
    }
  }),
)

function openExamModal() {
  draftDates.value = (dashboard.value?.examDates ?? []).map((d) => ({ ...d }))
  const firstCourse = coursesStore.activeCourses[0] ?? coursesStore.allCourses[0]
  newExam.course = firstCourse?.code ?? ''
  newExam.examType = 'Final Exam'
  newExam.label = ''
  newExam.date = ''
  newExam.time = ''
  newExam.note = ''
  examModalOpen.value = true
}

function addDraftExam() {
  if (!newExam.date || !newExam.course) return
  const examType = newExam.examType || 'Final Exam'
  const label = newExam.label.trim() || `${examType} ${newExam.course}`
  draftDates.value = [
    ...draftDates.value,
    {
      id: `exam-${Date.now().toString(36)}`,
      course: newExam.course,
      examType,
      label,
      date: newExam.date,
      time: newExam.time.trim() || undefined,
      note: newExam.note.trim() || undefined,
    },
  ].sort((a, b) => a.date.localeCompare(b.date) || (a.time ?? '').localeCompare(b.time ?? ''))
  newExam.label = ''
  newExam.date = ''
  newExam.time = ''
  newExam.note = ''
}

function removeDraftExam(id: string) {
  draftDates.value = draftDates.value.filter((d) => d.id !== id)
}

async function saveExamDates() {
  savingDates.value = true
  try {
    await studyHubApi.putPreference('exam_dates', draftDates.value)
    if (dashboard.value) {
      dashboard.value = { ...dashboard.value, examDates: [...draftDates.value] }
    }
    examModalOpen.value = false
    toast.success('Exam schedule saved.')
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to save exam dates.').message)
  } finally {
    savingDates.value = false
  }
}

function topicBarClass(acc: number): string {
  if (acc >= 80) return 'bar--good'
  if (acc >= 60) return 'bar--mid'
  return 'bar--low'
}

const latestCompleted = computed(() => dashboard.value?.recentAttempts[0] ?? null)

async function confirmResetContinue() {
  const item = dashboard.value?.continueItem
  if (!item || resettingContinue.value) return
  resettingContinue.value = true
  try {
    await studyHubApi.deleteAttempt(item.attemptId)
    try {
      localStorage.removeItem(`studyhub:draft:${item.attemptId}`)
      localStorage.removeItem(`studyhub:lock:${item.attemptId}`)
    } catch {
      // ignore storage errors
    }
    resetContinueModalOpen.value = false
    toast.success('In-progress session reset.')
    await load()
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to reset session.').message)
  } finally {
    resettingContinue.value = false
  }
}
</script>

<template>
  <PageHeader title="Dashboard">
    <template #actions>
      <AppButton variant="secondary" :icon="CalendarClock" @click="openExamModal">
        Exam Schedule
      </AppButton>
    </template>
  </PageHeader>

  <LoadingState v-if="loading" label="Loading dashboard…" />
  <AppAlert v-else-if="error" tone="error" title="Could not load dashboard">
    <p>{{ error }}</p>
    <AppButton class="retry" variant="secondary" size="sm" @click="load">Try again</AppButton>
  </AppAlert>

  <template v-else-if="dashboard">
    <!-- Continue Last Session Banner -->
    <section
      v-if="dashboard.continueItem"
      class="panel continue-card continue-card--active"
      aria-label="Resume last session"
    >
      <div class="continue-card__info">
        <div class="continue-card__tags">
          <AppBadge tone="warning" label="In Progress" />
          <AppBadge
            tone="info"
            :label="`${dashboard.continueItem.course} · ${coursesStore.sectionLabel(dashboard.continueItem.course, dashboard.continueItem.section)}`"
          />
        </div>
        <h2 class="t-h4">{{ dashboard.continueItem.packageTitle }}</h2>
        <p class="t-body-sm t-secondary">
          {{ dashboard.continueItem.answeredCount }} of {{ dashboard.continueItem.totalQuestions }} answered
          · saved {{ tanggalJam(dashboard.continueItem.updatedAt) }}
        </p>
      </div>
      <div class="continue-card__actions">
        <AppButton variant="secondary" :icon="Trash2" @click="resetContinueModalOpen = true">
          Reset Session
        </AppButton>
        <AppButton
          :icon="RotateCcw"
          :to="{ name: 'take', params: { attemptId: dashboard.continueItem.attemptId } }"
        >
          Resume Session
        </AppButton>
      </div>
    </section>

    <section
      v-else-if="latestCompleted"
      class="panel continue-card"
      aria-label="Last completed session"
    >
      <div class="continue-card__info">
        <div class="continue-card__tags">
          <AppBadge tone="success" label="Last Completed" />
          <AppBadge
            tone="info"
            :label="`${latestCompleted.course} · ${coursesStore.sectionLabel(latestCompleted.course, latestCompleted.section)}`"
          />
          <AppBadge
            v-if="latestCompleted.pendingSelfGradeCount > 0"
            tone="warning"
            :label="`${latestCompleted.pendingSelfGradeCount} pending self-grade`"
          />
        </div>
        <h2 class="t-h4">{{ latestCompleted.packageTitle }}</h2>
        <p class="t-body-sm t-secondary">
          Score <strong>{{ angka(latestCompleted.scoreEarned) }}/{{ angka(latestCompleted.scoreMax) }}</strong>
          ({{ persen(latestCompleted.scorePercent) }}) · duration {{ durasi(latestCompleted.elapsedSeconds) }} ·
          {{ tanggalJam(latestCompleted.submittedAt) }}
        </p>
      </div>
      <AppButton
        variant="secondary"
        :right-icon="ArrowRight"
        :to="{ name: 'result', params: { attemptId: latestCompleted.attemptId } }"
      >
        Review Results
      </AppButton>
    </section>

    <!-- Summary Stats -->
    <section class="cards" aria-label="Overview stats">
      <StatCard
        label="Practice Packages"
        :value="String(dashboard.summary.totalPackages)"
        :caption="`${dashboard.summary.totalQuestions} questions`"
      />
      <StatCard
        label="Completed Attempts"
        :value="String(dashboard.summary.completedAttempts)"
        :caption="
          dashboard.summary.inProgressAttempts > 0
            ? `${dashboard.summary.inProgressAttempts} in progress`
            : 'all finished'
        "
      />
      <StatCard
        label="Average Score"
        :value="persen(dashboard.summary.averageScorePercent)"
        :caption="dashboard.summary.completedAttempts > 0 ? 'across completed sets' : '—'"
      />
    </section>

    <!-- Countdown + Weak Topics 2-column row -->
    <div class="insight-grid">
      <section class="panel insight-card" aria-labelledby="countdown-title">
        <header class="insight-card__head">
          <h2 id="countdown-title" class="t-h4">
            <CalendarClock :size="18" :stroke-width="1.75" aria-hidden="true" />
            Upcoming Exams
          </h2>
          <AppButton size="sm" variant="tertiary" :icon="Pencil" @click="openExamModal">Edit</AppButton>
        </header>

        <div v-if="examCountdowns.length === 0" class="empty-inline">
          <p class="t-body-sm t-secondary">No upcoming exams scheduled yet.</p>
          <AppButton size="sm" variant="secondary" :icon="CalendarClock" @click="openExamModal">
            Add Exam Date
          </AppButton>
        </div>

        <ul v-else class="exam-list">
          <li v-for="item in examCountdowns" :key="item.id" class="exam-row">
            <div class="exam-date" :class="`exam-date--${item.meta.urgency}`" aria-hidden="true">
              <span class="exam-date__month">{{ item.dateParts.month }}</span>
              <span class="exam-date__day">{{ item.dateParts.day }}</span>
            </div>

            <div class="exam-row__body">
              <div class="exam-row__title-line">
                <strong class="exam-row__title">{{ item.label }}</strong>
                <span v-if="item.subtag" class="exam-row__course">{{ item.subtag }}</span>
              </div>
              <div class="exam-row__meta">
                <span class="exam-meta-item">
                  <Clock :size="13" :stroke-width="1.9" aria-hidden="true" />
                  <span>
                    {{ item.dateParts.weekday }}<template v-if="item.time"> · {{ item.time }}</template>
                  </span>
                </span>
                <span v-if="item.note" class="exam-meta-item">
                  <MapPin :size="13" :stroke-width="1.9" aria-hidden="true" />
                  <span>{{ item.note }}</span>
                </span>
              </div>
            </div>

            <span class="exam-countdown" :class="`exam-countdown--${item.meta.urgency}`">
              <span class="exam-countdown__dot" aria-hidden="true" />
              {{ item.meta.label }}
            </span>
          </li>
        </ul>
      </section>

      <section class="panel insight-card" aria-labelledby="weak-title">
        <header class="insight-card__head">
          <h2 id="weak-title" class="t-h4">
            <TrendingDown :size="18" :stroke-width="1.75" aria-hidden="true" />
            Focus Areas
          </h2>
        </header>

        <div v-if="dashboard.weakTopics.length === 0" class="empty-inline">
          <p class="t-body-sm t-secondary">Complete a practice package to reveal topics that need review.</p>
        </div>

        <ul v-else class="weak-list">
          <li v-for="wt in dashboard.weakTopics" :key="`${wt.course}-${wt.topic}`" class="weak-item">
            <div class="weak-item__top">
              <div class="weak-item__title">
                <AppBadge tone="outline" :label="wt.course" />
                <strong>{{ wt.topic }}</strong>
                <span class="t-caption t-secondary">({{ wt.questionCount }})</span>
              </div>
              <strong class="weak-item__pct">{{ persen(wt.accuracyPercent) }}</strong>
            </div>
            <div class="bar-track" aria-hidden="true">
              <div
                class="bar-fill"
                :class="topicBarClass(wt.accuracyPercent)"
                :style="{ width: `${Math.min(100, wt.accuracyPercent)}%` }"
              />
            </div>
            <div v-if="wt.recommendedPackageId && wt.recommendedSection" class="weak-item__foot">
              <span class="t-caption t-secondary">{{ wt.recommendedPackageTitle }}</span>
              <RouterLink
                class="weak-item__cta"
                :to="{
                  name: 'section-detail',
                  params: {
                    course: courseSlug(wt.course),
                    section: wt.recommendedSection,
                    packageId: wt.recommendedPackageId,
                  },
                }"
              >
                <Target :size="13" :stroke-width="2" aria-hidden="true" />
                Practice
              </RouterLink>
            </div>
          </li>
        </ul>
      </section>
    </div>

    <!-- Course Progress -->
    <section class="section" aria-labelledby="matkul-title">
      <h2 id="matkul-title" class="t-h4">Course Progress</h2>
      <div class="courses">
        <article v-for="row in courseRows" :key="row.course.slug" class="panel course-card">
          <header class="course-card__head">
            <div class="course-card__head-top">
              <div class="course-card__title-wrap">
                <h3 class="course-card__code">{{ row.course.code }}</h3>
                <p class="course-card__name">{{ row.course.name }}</p>
              </div>
              <div class="course-card__stat">
                <span
                  class="course-card__pct"
                  :class="{
                    'course-card__pct--active': row.overallPct > 0 && row.overallPct < 100,
                    'course-card__pct--done': row.overallPct === 100 && row.totalPackages > 0,
                  }"
                >
                  {{ row.overallPct }}%
                </span>
                <span class="course-card__ratio">
                  {{ row.attemptedPackages }}/{{ row.totalPackages }} done
                </span>
              </div>
            </div>
            <div class="course-card__bar" aria-hidden="true">
              <div
                class="course-card__bar-fill"
                :class="{ 'course-card__bar-fill--done': row.overallPct === 100 && row.totalPackages > 0 }"
                :style="{ width: `${row.overallPct}%` }"
              />
            </div>
          </header>

          <ul class="course-card__list">
            <li v-for="item in row.sections" :key="item.section.id" class="course-card__item">
              <RouterLink
                class="course-row"
                :to="{ name: 'section', params: { course: row.course.slug, section: item.section.id } }"
              >
                <span class="course-row__name">{{ item.section.label }}</span>
                <span class="course-row__right">
                  <span v-if="item.avgBest !== null" class="course-row__best">
                    avg {{ persen(item.avgBest) }}
                  </span>
                  <span class="course-row__count">
                    <template v-if="item.total > 0">
                      <strong :class="{ 'course-row__done': item.done > 0 }">{{ item.done }}</strong>/{{ item.total }} pkgs
                    </template>
                    <template v-else>0 pkgs</template>
                  </span>
                  <span class="course-row__mini-track" aria-hidden="true">
                    <span
                      class="course-row__mini-fill"
                      :class="{ 'course-row__mini-fill--done': item.pct === 100 && item.total > 0 }"
                      :style="{ width: `${item.pct}%` }"
                    />
                  </span>
                  <ChevronRight class="course-row__chev" :size="16" :stroke-width="2" aria-hidden="true" />
                </span>
              </RouterLink>
            </li>
          </ul>
        </article>
      </div>
    </section>

    <!-- Recent Scores per Package -->
    <section class="section" aria-labelledby="skor-title">
      <h2 id="skor-title" class="t-h4">Recent Scores</h2>
      <div class="panel scores">
        <p v-if="dashboard.recentScores.length === 0" class="t-body-sm t-secondary">
          No completed attempts yet.
        </p>
        <ul v-else>
          <li v-for="row in dashboard.recentScores" :key="row.packageId" class="score-row">
            <div class="score-row__main">
              <div class="score-row__head">
                <AppBadge
                  tone="outline"
                  :label="`${row.course} · ${coursesStore.sectionLabel(row.course, row.section)}`"
                />
                <RouterLink
                  class="score-row__title"
                  :to="{
                    name: 'section-detail',
                    params: { course: courseSlug(row.course), section: row.section, packageId: row.packageId },
                  }"
                >
                  {{ row.packageTitle }}
                </RouterLink>
              </div>
              <span class="t-caption t-secondary">
                {{ row.attemptCount }}× attempted · last {{ tanggalJam(row.lastSubmittedAt) }}
              </span>
            </div>
            <div class="score-row__right">
              <div class="score-nums">
                <span>Latest: <strong>{{ persen(row.lastScorePercent) }}</strong></span>
                <span class="t-secondary">Best: <strong>{{ persen(row.bestScorePercent) }}</strong></span>
              </div>
              <AppButton
                size="sm"
                variant="secondary"
                :to="{ name: 'result', params: { attemptId: row.lastAttemptId } }"
              >
                Review
              </AppButton>
            </div>
          </li>
        </ul>
      </div>
    </section>

    <!-- Reset In-Progress Session Modal -->
    <AppModal
      v-model:open="resetContinueModalOpen"
      title="Reset this session?"
      description="All unsaved answers in this in-progress attempt will be discarded so you can start fresh."
      :busy="resettingContinue"
    >
      <template #footer>
        <AppButton variant="secondary" :disabled="resettingContinue" @click="resetContinueModalOpen = false">
          Cancel
        </AppButton>
        <AppButton
          variant="destructive"
          :loading="resettingContinue"
          loading-text="Resetting…"
          @click="confirmResetContinue"
        >
          Reset Session
        </AppButton>
      </template>
    </AppModal>

    <!-- Exam Countdown Editor Modal -->
    <AppModal
      v-model:open="examModalOpen"
      size="lg"
      title="Upcoming Exam Schedule"
      description="Track your upcoming finals, midterms, quizzes, and lab exams on your Dashboard."
      :busy="savingDates"
    >
      <div class="exam-form">
        <div class="exam-form__row">
          <SelectField v-model="newExam.course" label="Course" :options="COURSE_OPTIONS" />
          <SelectField v-model="newExam.examType" label="Exam type" :options="EXAM_TYPE_OPTIONS" />
        </div>
        <div class="exam-form__row">
          <TextField v-model="newExam.date" label="Exam date" type="date" required />
          <TextField v-model="newExam.time" label="Start time (optional)" type="time" />
        </div>
        <div class="exam-form__row">
          <TextField
            v-model="newExam.label"
            label="Exam title (optional)"
            placeholder="e.g., KASDAD Final Exam"
          />
          <TextField
            v-model="newExam.note"
            label="Room / notes (optional)"
            placeholder="e.g., Room 2301 · Open Book"
          />
        </div>
        <AppButton
          size="sm"
          variant="secondary"
          :icon="Plus"
          :disabled="!newExam.date || !newExam.course"
          @click="addDraftExam"
        >
          Add to List
        </AppButton>
      </div>

      <ul v-if="draftDates.length" class="draft-list">
        <li v-for="d in draftDates" :key="d.id" class="draft-item">
          <div>
            <strong>{{ d.label }}</strong>
            <p class="t-caption t-secondary">
              {{ d.course }} · {{ d.examType || 'Exam' }} · {{ tanggal(`${d.date}T00:00:00`) }}<template v-if="d.time"> · {{ d.time }}</template><template v-if="d.note"> · {{ d.note }}</template>
            </p>
          </div>
          <button
            type="button"
            class="del-btn"
            :aria-label="`Remove ${d.label}`"
            @click="removeDraftExam(d.id)"
          >
            <Trash2 :size="16" :stroke-width="1.75" />
          </button>
        </li>
      </ul>
      <p v-else class="t-body-sm t-secondary">No exam dates added yet.</p>

      <template #footer>
        <AppButton variant="secondary" :disabled="savingDates" @click="examModalOpen = false">
          Cancel
        </AppButton>
        <AppButton :loading="savingDates" loading-text="Saving…" @click="saveExamDates">
          Save Schedule
        </AppButton>
      </template>
    </AppModal>
  </template>
</template>

<style scoped>
.continue-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-4);
  padding: var(--space-5) var(--space-6);
  border-left: 4px solid var(--action-primary);
}
.continue-card--active {
  border-left-color: var(--warning);
  background: linear-gradient(90deg, var(--warning-subtle) 0%, var(--bg-surface) 38%);
}
.continue-card__info {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  flex: 1 1 320px;
  min-width: 0;
}
.continue-card__tags {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin-bottom: 2px;
}
.continue-card__actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.cards {
  display: grid;
  grid-template-columns: repeat(auto-fit, minmax(200px, 1fr));
  gap: var(--space-4);
}
.insight-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
  align-items: start;
}
.insight-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-5) var(--space-6);
}
.insight-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}
.insight-card__head h2 {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
}
.empty-inline {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: var(--space-3);
}
.exam-list {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 0;
  list-style: none;
}
.exam-row {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-1);
  border-top: 1px solid var(--divider);
}
.exam-row:first-child {
  padding-top: 0;
  border-top: 0;
}
.exam-row:last-child {
  padding-bottom: 0;
}
.exam-date {
  flex: none;
  display: flex;
  flex-direction: column;
  align-items: center;
  justify-content: center;
  width: 48px;
  height: 50px;
  border-radius: var(--radius-md);
  line-height: 1;
  font-variant-numeric: tabular-nums;
}
.exam-date__month {
  font-size: 10px;
  font-weight: 700;
  letter-spacing: 0.08em;
  margin-bottom: 3px;
}
.exam-date__day {
  font-size: 18px;
  font-weight: 700;
}
.exam-date--urgent {
  background: var(--error-subtle);
  color: var(--error);
}
.exam-date--soon {
  background: var(--warning-subtle);
  color: var(--warning);
}
.exam-date--upcoming {
  background: var(--action-primary-subtle);
  color: var(--action-primary);
}
.exam-date--past {
  background: var(--bg-sunken);
  color: var(--text-tertiary);
}
.exam-row__body {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1 1 auto;
  min-width: 0;
}
.exam-row__title-line {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.exam-row__title {
  font-size: 15px;
  line-height: 20px;
  font-weight: 600;
  color: var(--text-primary);
}
.exam-row__course {
  display: inline-flex;
  align-items: center;
  padding: 2px 7px;
  border-radius: var(--radius-sm);
  background: var(--bg-page);
  color: var(--text-secondary);
  font-size: 11px;
  line-height: 16px;
  font-weight: 600;
  letter-spacing: 0.02em;
}
.exam-row__meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-3);
  font-size: 13px;
  line-height: 18px;
  color: var(--text-secondary);
}
.exam-meta-item {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  min-width: 0;
}
.exam-meta-item svg {
  flex: none;
  color: var(--text-tertiary);
}
.exam-countdown {
  flex: none;
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 5px 11px;
  border-radius: var(--radius-full);
  font-size: 12px;
  line-height: 16px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.exam-countdown__dot {
  width: 6px;
  height: 6px;
  border-radius: var(--radius-full);
  background: currentColor;
}
.exam-countdown--urgent {
  background: var(--error-subtle);
  color: var(--error);
}
.exam-countdown--soon {
  background: var(--warning-subtle);
  color: var(--warning);
}
.exam-countdown--upcoming {
  background: var(--info-subtle);
  color: var(--info);
}
.exam-countdown--past {
  background: var(--bg-sunken);
  color: var(--text-tertiary);
}
.weak-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  margin: 0;
  padding: 0;
  list-style: none;
}
.weak-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding-top: var(--space-3);
  border-top: 1px solid var(--divider);
}
.weak-item:first-child {
  padding-top: 0;
  border-top: 0;
}
.weak-item__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}
.weak-item__title {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
  font-size: 14px;
}
.weak-item__pct {
  font-size: 14px;
  font-variant-numeric: tabular-nums;
}
.bar-track {
  height: 7px;
  border-radius: var(--radius-full);
  background: var(--bg-sunken);
  overflow: hidden;
}
.bar-fill {
  height: 100%;
  border-radius: var(--radius-full);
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
.weak-item__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.weak-item__cta {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 13px;
  font-weight: 600;
  text-decoration: none;
}
.weak-item__cta:hover {
  text-decoration: underline;
}
.section {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
.courses {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
  align-items: start;
}
.course-card {
  display: flex;
  flex-direction: column;
  padding: var(--space-5) var(--space-6) var(--space-4);
}
.course-card__head {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding-bottom: var(--space-4);
  border-bottom: 1px solid var(--divider);
}
.course-card__head-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-3);
}
.course-card__title-wrap {
  min-width: 0;
}
.course-card__code {
  margin: 0;
  font-size: 17px;
  line-height: 24px;
  font-weight: 700;
  letter-spacing: -0.01em;
  color: var(--text-primary);
}
.course-card__name {
  margin: 2px 0 0;
  font-size: 13px;
  line-height: 18px;
  color: var(--text-secondary);
}
.course-card__stat {
  flex: none;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  font-variant-numeric: tabular-nums;
}
.course-card__pct {
  font-size: 16px;
  line-height: 22px;
  font-weight: 700;
  color: var(--text-tertiary);
}
.course-card__pct--active {
  color: var(--action-primary);
}
.course-card__pct--done {
  color: var(--success);
}
.course-card__ratio {
  font-size: 12px;
  line-height: 16px;
  color: var(--text-tertiary);
}
.course-card__bar {
  height: 5px;
  border-radius: var(--radius-full);
  background: var(--bg-sunken);
  overflow: hidden;
}
.course-card__bar-fill {
  height: 100%;
  border-radius: var(--radius-full);
  background: var(--action-primary);
  transition: width 220ms ease;
}
.course-card__bar-fill--done {
  background: var(--success);
}
.course-card__list {
  display: flex;
  flex-direction: column;
  margin: var(--space-2) 0 0;
  padding: 0;
  list-style: none;
}
.course-card__item + .course-card__item {
  border-top: 1px solid var(--divider);
}
.course-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  margin: 2px calc(var(--space-3) * -1);
  padding: 9px var(--space-3);
  border-radius: var(--radius-md);
  color: var(--text-primary);
  text-decoration: none;
  transition: background-color 140ms ease, color 140ms ease;
}
.course-row:hover {
  background: var(--action-primary-subtle);
  color: var(--action-primary);
}
.course-row:hover .course-row__chev {
  color: var(--action-primary);
  transform: translateX(2px);
}
.course-row__name {
  flex: 1 1 auto;
  min-width: 0;
  font-size: 14px;
  line-height: 20px;
  font-weight: 600;
}
.course-row__right {
  flex: none;
  display: inline-flex;
  align-items: center;
  gap: var(--space-3);
  font-variant-numeric: tabular-nums;
}
.course-row__best {
  padding: 2px 7px;
  border-radius: var(--radius-full);
  background: var(--success-subtle);
  color: var(--success);
  font-size: 11px;
  line-height: 16px;
  font-weight: 600;
}
.course-row__count {
  min-width: 68px;
  text-align: right;
  font-size: 13px;
  line-height: 18px;
  color: var(--text-tertiary);
}
.course-row__done {
  color: var(--action-primary);
}
.course-row__mini-track {
  display: inline-flex;
  width: 44px;
  height: 4px;
  border-radius: var(--radius-full);
  background: var(--bg-sunken);
  overflow: hidden;
}
.course-row__mini-fill {
  display: block;
  height: 100%;
  border-radius: var(--radius-full);
  background: var(--action-primary);
}
.course-row__mini-fill--done {
  background: var(--success);
}
.course-row__chev {
  flex: none;
  color: var(--text-disabled);
  transition: transform 140ms ease, color 140ms ease;
}
.scores {
  padding: var(--space-4) var(--space-6);
}
.scores ul {
  margin: 0;
  padding: 0;
  list-style: none;
}
.score-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-3) 0;
  border-top: 1px solid var(--divider);
}
.score-row:first-child {
  border-top: 0;
  padding-top: 0;
}
.score-row__main {
  display: flex;
  flex-direction: column;
  gap: 4px;
  flex: 1 1 280px;
  min-width: 0;
}
.score-row__head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.score-row__title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary);
  text-decoration: none;
}
.score-row__title:hover {
  color: var(--action-primary);
  text-decoration: underline;
}
.score-row__right {
  display: flex;
  align-items: center;
  gap: var(--space-4);
}
.score-nums {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  font-size: 13px;
  line-height: 18px;
  font-variant-numeric: tabular-nums;
}
.exam-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.exam-form__row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}
.draft-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin: 0;
  padding: 0;
  list-style: none;
  max-height: 210px;
  overflow-y: auto;
}
.draft-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  font-size: 14px;
}
.del-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--error);
}
.del-btn:hover {
  background: var(--error-subtle);
}
.retry {
  margin-top: var(--space-3);
}
@media (max-width: 960px) {
  .insight-grid,
  .courses {
    grid-template-columns: minmax(0, 1fr);
  }
}
@media (max-width: 640px) {
  .continue-card,
  .insight-card,
  .course-card,
  .scores {
    padding: var(--space-4);
  }
  .cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: var(--space-3);
  }
  .exam-form__row {
    grid-template-columns: minmax(0, 1fr);
  }
  .course-row__mini-track {
    display: none;
  }
  .score-row__right {
    width: 100%;
    justify-content: space-between;
  }
  .score-nums {
    align-items: flex-start;
  }
}
</style>
