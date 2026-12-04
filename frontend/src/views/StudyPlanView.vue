<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  ArrowRight,
  CalendarCheck2,
  Check,
  Clock,
  Pencil,
  Plus,
  Trash2,
} from 'lucide-vue-next'
import { studyHubApi, type StudyPlanItem } from '@/api/studyHub'
import type { PackageSummary } from '@/schemas/package.schema'
import { useCoursesStore } from '@/stores/courses'
import { useToast } from '@/composables/useToast'
import { parseApiError } from '@/utils/apiError'
import { persen, tanggal } from '@/utils/format'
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
const saving = ref(false)
const plans = ref<StudyPlanItem[]>([])
const packages = ref<PackageSummary[]>([])

const statusFilter = ref<'all' | 'pending' | 'done'>('all')
const courseFilter = ref<string>('all')

const modalOpen = ref(false)
const editingId = ref<string | null>(null)
const form = reactive({
  date: '',
  startTime: '',
  endTime: '',
  course: '',
  section: 'all',
  packageId: '',
  note: '',
})

function todayIso(): string {
  const d = new Date()
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function normalizePlans(raw: unknown): StudyPlanItem[] {
  if (!Array.isArray(raw)) return []
  return raw
    .filter((item): item is Record<string, unknown> => Boolean(item && typeof item === 'object'))
    .map((item) => ({
      id: String(item.id ?? ''),
      date: String(item.date ?? ''),
      startTime: item.startTime ? String(item.startTime) : undefined,
      endTime: item.endTime ? String(item.endTime) : undefined,
      course: String(item.course ?? '').toUpperCase(),
      section: String(item.section ?? ''),
      packageId: String(item.packageId ?? ''),
      packageTitle: String(item.packageTitle ?? ''),
      note: item.note ? String(item.note) : undefined,
      done: Boolean(item.done),
      createdAt: String(item.createdAt ?? new Date().toISOString()),
    }))
    .filter((item) => item.id && item.date && item.packageId)
}

function sortPlans(list: StudyPlanItem[]): StudyPlanItem[] {
  return [...list].sort(
    (a, b) =>
      a.date.localeCompare(b.date) ||
      (a.startTime ?? '99:99').localeCompare(b.startTime ?? '99:99') ||
      a.createdAt.localeCompare(b.createdAt),
  )
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [, prefs, pkgList] = await Promise.all([
      coursesStore.load(),
      studyHubApi.listPreferences(),
      studyHubApi.listPackages(),
    ])
    packages.value = pkgList
    plans.value = sortPlans(normalizePlans(prefs.study_plan))
  } catch (e) {
    error.value = parseApiError(e, 'Failed to load study plan.').message
  } finally {
    loading.value = false
  }
}

onMounted(load)

const packageMap = computed(() => {
  const map = new Map<string, PackageSummary>()
  for (const p of packages.value) map.set(p.id, p)
  return map
})

function courseSlug(code: string): string {
  return coursesStore.findCourse(code)?.slug ?? code.toLowerCase()
}

const COURSE_FILTER_OPTIONS = computed(() => [
  { value: 'all', label: 'All courses' },
  ...coursesStore.activeCourses.map((c) => ({ value: c.code, label: c.code })),
])

const STATUS_FILTER_OPTIONS = [
  { value: 'all', label: 'All statuses' },
  { value: 'pending', label: 'Pending' },
  { value: 'done', label: 'Completed' },
]

const FORM_COURSE_OPTIONS = computed(() =>
  coursesStore.activeCourses.map((c) => ({ value: c.code, label: `${c.code} — ${c.name}` })),
)

const FORM_SECTION_OPTIONS = computed(() => {
  const course = coursesStore.findCourse(form.course)
  const isEnglish = course?.code.toUpperCase() === 'ENGLISH'
  const sections = (course?.sections ?? []).filter((s) => !(isEnglish && s.id.toLowerCase() === 'performance'))
  return [
    { value: 'all', label: 'All sections' },
    ...sections.map((s) => ({ value: s.id, label: s.label })),
  ]
})

const availableFormPackages = computed(() =>
  packages.value.filter(
    (p) =>
      p.course === form.course &&
      (form.section === 'all' || p.section === form.section),
  ),
)

const FORM_PACKAGE_OPTIONS = computed(() =>
  availableFormPackages.value.map((p) => ({
    value: p.id,
    label: `[${coursesStore.sectionLabel(p.course, p.section)}] ${p.title} (${p.questionCount} Qs · ${p.suggestedMinutes} min)`,
  })),
)

watch(
  () => [form.course, form.section],
  () => {
    const valid = availableFormPackages.value.some((p) => p.id === form.packageId)
    if (!valid) {
      form.packageId = availableFormPackages.value[0]?.id ?? ''
    }
  },
)

const today = computed(() => todayIso())

const stats = computed(() => {
  const todayPending = plans.value.filter((p) => !p.done && p.date === today.value).length
  const upcomingPending = plans.value.filter((p) => !p.done && p.date > today.value).length
  const overduePending = plans.value.filter((p) => !p.done && p.date < today.value).length
  const doneCount = plans.value.filter((p) => p.done).length
  return { todayPending, upcomingPending, overduePending, doneCount }
})

const filteredPlans = computed(() =>
  plans.value.filter((item) => {
    if (statusFilter.value === 'pending' && item.done) return false
    if (statusFilter.value === 'done' && !item.done) return false
    if (courseFilter.value !== 'all' && item.course !== courseFilter.value) return false
    return true
  }),
)

const groupedPlans = computed(() => {
  const overdue: StudyPlanItem[] = []
  const forToday: StudyPlanItem[] = []
  const upcoming: StudyPlanItem[] = []
  const completed: StudyPlanItem[] = []

  for (const item of filteredPlans.value) {
    if (item.done) {
      completed.push(item)
    } else if (item.date < today.value) {
      overdue.push(item)
    } else if (item.date === today.value) {
      forToday.push(item)
    } else {
      upcoming.push(item)
    }
  }

  return [
    { key: 'overdue', title: 'Overdue', tone: 'error' as const, items: overdue },
    { key: 'today', title: 'Today', tone: 'warning' as const, items: forToday },
    { key: 'upcoming', title: 'Upcoming', tone: 'info' as const, items: upcoming },
    { key: 'done', title: 'Completed', tone: 'success' as const, items: completed.reverse() },
  ].filter((g) => g.items.length > 0)
})

function formatTimeRange(item: StudyPlanItem): string {
  if (item.startTime && item.endTime) return `${item.startTime}–${item.endTime}`
  if (item.startTime) return item.startTime
  return ''
}

function openAddModal() {
  editingId.value = null
  const defaultCourse =
    courseFilter.value !== 'all'
      ? courseFilter.value
      : (coursesStore.activeCourses[0]?.code ?? coursesStore.allCourses[0]?.code ?? '')
  form.date = todayIso()
  form.startTime = ''
  form.endTime = ''
  form.course = defaultCourse
  form.section = 'all'
  const firstPkg = packages.value.find((p) => p.course === defaultCourse)
  form.packageId = firstPkg?.id ?? ''
  form.note = ''
  modalOpen.value = true
}

function openEditModal(item: StudyPlanItem) {
  editingId.value = item.id
  form.date = item.date
  form.startTime = item.startTime ?? ''
  form.endTime = item.endTime ?? ''
  form.course = item.course
  form.section = item.section || 'all'
  form.packageId = item.packageId
  form.note = item.note ?? ''
  modalOpen.value = true
}

async function persistPlans(next: StudyPlanItem[], successMsg?: string) {
  saving.value = true
  try {
    const sorted = sortPlans(next)
    await studyHubApi.putPreference('study_plan', sorted)
    plans.value = sorted
    if (successMsg) toast.success(successMsg)
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to save study plan.').message)
  } finally {
    saving.value = false
  }
}

async function submitForm() {
  if (!form.date || !form.packageId) return
  const pkg = packageMap.value.get(form.packageId)
  if (!pkg) {
    toast.error('Selected package not found.')
    return
  }

  if (editingId.value) {
    const next = plans.value.map((p) =>
      p.id === editingId.value
        ? {
            ...p,
            date: form.date,
            startTime: form.startTime.trim() || undefined,
            endTime: form.endTime.trim() || undefined,
            course: pkg.course,
            section: pkg.section,
            packageId: pkg.id,
            packageTitle: pkg.title,
            note: form.note.trim() || undefined,
          }
        : p,
    )
    await persistPlans(next, 'Study plan updated.')
  } else {
    const created: StudyPlanItem = {
      id: `plan-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 6)}`,
      date: form.date,
      startTime: form.startTime.trim() || undefined,
      endTime: form.endTime.trim() || undefined,
      course: pkg.course,
      section: pkg.section,
      packageId: pkg.id,
      packageTitle: pkg.title,
      note: form.note.trim() || undefined,
      done: false,
      createdAt: new Date().toISOString(),
    }
    await persistPlans([...plans.value, created], 'Study session added to plan.')
  }
  modalOpen.value = false
}

async function toggleDone(item: StudyPlanItem) {
  const next = plans.value.map((p) => (p.id === item.id ? { ...p, done: !p.done } : p))
  await persistPlans(next)
}

async function removePlan(item: StudyPlanItem) {
  const next = plans.value.filter((p) => p.id !== item.id)
  await persistPlans(next, 'Study session removed.')
}
</script>

<template>
  <PageHeader title="Study Plan" subtitle="Schedule your practice sessions and stay on pace for exam day.">
    <template #actions>
      <AppButton :icon="Plus" @click="openAddModal">Add Session</AppButton>
    </template>
  </PageHeader>

  <LoadingState v-if="loading" label="Loading study plan…" />
  <AppAlert v-else-if="error" tone="error" title="Could not load study plan">
    <p>{{ error }}</p>
    <AppButton class="retry" variant="secondary" size="sm" @click="load">Try again</AppButton>
  </AppAlert>

  <template v-else>
    <!-- Summary cards -->
    <section class="cards" aria-label="Study plan summary">
      <StatCard
        label="Due Today"
        :value="String(stats.todayPending)"
        :caption="stats.overduePending > 0 ? `${stats.overduePending} overdue` : 'on track'"
      />
      <StatCard
        label="Upcoming"
        :value="String(stats.upcomingPending)"
        caption="scheduled sessions"
      />
      <StatCard
        label="Completed"
        :value="String(stats.doneCount)"
        :caption="`of ${plans.length} planned`"
      />
    </section>

    <!-- Filter bar -->
    <section class="panel filter-bar" aria-label="Filter study plans">
      <SelectField v-model="courseFilter" label="Course" :options="COURSE_FILTER_OPTIONS" />
      <SelectField v-model="statusFilter" label="Status" :options="STATUS_FILTER_OPTIONS" />
    </section>

    <!-- Empty state -->
    <section v-if="groupedPlans.length === 0" class="panel empty-state">
      <CalendarCheck2 :size="32" :stroke-width="1.5" class="empty-state__icon" aria-hidden="true" />
      <p class="t-h4">No study sessions planned yet</p>
      <p class="t-body-sm t-secondary">
        Pick a date, time window, and practice package to build a focused study schedule.
      </p>
      <AppButton :icon="Plus" @click="openAddModal">Create First Session</AppButton>
    </section>

    <!-- Grouped schedule list -->
    <div v-else class="plan-groups">
      <section v-for="group in groupedPlans" :key="group.key" class="plan-group">
        <header class="plan-group__head">
          <h2 class="t-h4">{{ group.title }}</h2>
          <AppBadge :tone="group.tone" :label="`${group.items.length} ${group.items.length === 1 ? 'session' : 'sessions'}`" />
        </header>

        <ul class="plan-list">
          <li
            v-for="item in group.items"
            :key="item.id"
            class="panel plan-card"
            :class="{ 'plan-card--done': item.done }"
          >
            <button
              type="button"
              class="check-btn"
              :class="{ 'check-btn--checked': item.done }"
              :aria-label="item.done ? 'Mark as pending' : 'Mark as completed'"
              :aria-pressed="item.done"
              :disabled="saving"
              @click="toggleDone(item)"
            >
              <Check v-if="item.done" :size="14" :stroke-width="2.5" aria-hidden="true" />
            </button>

            <div class="plan-card__body">
              <div class="plan-card__meta">
                <span class="plan-card__when">
                  <Clock :size="13" :stroke-width="2" aria-hidden="true" />
                  {{ tanggal(`${item.date}T00:00:00`) }}
                  <template v-if="formatTimeRange(item)"> · {{ formatTimeRange(item) }}</template>
                </span>
                <AppBadge
                  tone="outline"
                  :label="`${item.course} · ${coursesStore.sectionLabel(item.course, item.section)}`"
                />
                <AppBadge
                  v-if="packageMap.get(item.packageId)?.bestScorePercent !== null && packageMap.get(item.packageId)?.bestScorePercent !== undefined"
                  tone="success"
                  :label="`Best ${persen(packageMap.get(item.packageId)!.bestScorePercent)}`"
                />
              </div>

              <p class="plan-card__title">{{ packageMap.get(item.packageId)?.title ?? item.packageTitle }}</p>

              <p class="t-caption t-secondary">
                <template v-if="packageMap.get(item.packageId)">
                  {{ packageMap.get(item.packageId)!.questionCount }} questions ·
                  {{ packageMap.get(item.packageId)!.suggestedMinutes }} min
                </template>
                <template v-if="item.note">
                  <template v-if="packageMap.get(item.packageId)"> · </template>{{ item.note }}
                </template>
              </p>
            </div>

            <div class="plan-card__actions">
              <AppButton
                v-if="packageMap.get(item.packageId)"
                size="sm"
                :variant="item.done ? 'secondary' : 'primary'"
                :right-icon="ArrowRight"
                :to="{
                  name: 'section-detail',
                  params: {
                    course: courseSlug(item.course),
                    section: packageMap.get(item.packageId)!.section,
                    packageId: item.packageId,
                  },
                }"
              >
                {{ item.done ? 'Open' : 'Start' }}
              </AppButton>
              <button
                type="button"
                class="icon-btn"
                aria-label="Edit session"
                :disabled="saving"
                @click="openEditModal(item)"
              >
                <Pencil :size="15" :stroke-width="1.75" />
              </button>
              <button
                type="button"
                class="icon-btn icon-btn--danger"
                aria-label="Delete session"
                :disabled="saving"
                @click="removePlan(item)"
              >
                <Trash2 :size="15" :stroke-width="1.75" />
              </button>
            </div>
          </li>
        </ul>
      </section>
    </div>

    <!-- Add / Edit Study Plan Modal -->
    <AppModal
      v-model:open="modalOpen"
      size="lg"
      :title="editingId ? 'Edit Study Session' : 'Add Study Session'"
      description="Choose a time slot and pick the practice package you plan to complete."
      :busy="saving"
    >
      <div class="plan-form">
        <div class="plan-form__row plan-form__row--3">
          <TextField v-model="form.date" label="Date" type="date" required />
          <TextField v-model="form.startTime" label="Start time" type="time" optional />
          <TextField v-model="form.endTime" label="End time" type="time" optional />
        </div>

        <div class="plan-form__row">
          <SelectField v-model="form.course" label="Course" :options="FORM_COURSE_OPTIONS" />
          <SelectField v-model="form.section" label="Section filter" :options="FORM_SECTION_OPTIONS" />
        </div>

        <SelectField
          v-model="form.packageId"
          label="Practice package"
          :options="FORM_PACKAGE_OPTIONS"
          :disabled="FORM_PACKAGE_OPTIONS.length === 0"
        />
        <p v-if="FORM_PACKAGE_OPTIONS.length === 0" class="t-caption t-secondary">
          No packages found in this course or section yet.
        </p>

        <TextField
          v-model="form.note"
          label="Goal / notes (optional)"
          placeholder="e.g., Target ≥ 80%, focus on timed reading"
        />
      </div>

      <template #footer>
        <AppButton variant="secondary" :disabled="saving" @click="modalOpen = false">
          Cancel
        </AppButton>
        <AppButton
          :loading="saving"
          loading-text="Saving…"
          :disabled="!form.date || !form.packageId"
          @click="submitForm"
        >
          {{ editingId ? 'Save Changes' : 'Add Session' }}
        </AppButton>
      </template>
    </AppModal>
  </template>
</template>

<style scoped>
.cards {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-4);
}
.filter-bar {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
  padding: var(--space-4) var(--space-5);
}
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: var(--space-3);
  padding: var(--space-10) var(--space-6);
}
.empty-state__icon {
  color: var(--text-tertiary);
}
.plan-groups {
  display: flex;
  flex-direction: column;
  gap: var(--space-6);
}
.plan-group {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}
.plan-group__head {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}
.plan-list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}
.plan-card {
  display: flex;
  align-items: center;
  gap: var(--space-4);
  padding: var(--space-4) var(--space-5);
  transition: border-color var(--duration-fast) var(--ease-standard);
}
.plan-card--done {
  opacity: 0.72;
}
.plan-card--done .plan-card__title {
  text-decoration: line-through;
  color: var(--text-secondary);
}
.check-btn {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border-radius: 6px;
  border: 2px solid var(--border-strong);
  background: var(--bg-surface);
  color: #ffffff;
  transition: background var(--duration-fast), border-color var(--duration-fast);
}
.check-btn:hover {
  border-color: var(--action-primary);
}
.check-btn--checked {
  background: var(--status-success-fg, #15803d);
  border-color: var(--status-success-fg, #15803d);
}
.plan-card__body {
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.plan-card__meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.plan-card__when {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
}
.plan-card__title {
  font-size: 15px;
  line-height: 22px;
  font-weight: 700;
  color: var(--text-primary);
}
.plan-card__actions {
  flex: none;
  display: flex;
  align-items: center;
  gap: var(--space-2);
}
.icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: var(--radius-md);
  border: 1px solid var(--border-default);
  background: var(--bg-surface);
  color: var(--text-secondary);
}
.icon-btn:hover {
  border-color: var(--border-strong);
  color: var(--text-primary);
}
.icon-btn--danger:hover {
  border-color: var(--status-error-border);
  background: var(--status-error-bg);
  color: var(--status-error-fg);
}
.plan-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}
.plan-form__row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
  align-items: end;
}
.plan-form__row--3 {
  grid-template-columns: 1.25fr 1fr 1fr;
}
.retry {
  margin-top: var(--space-3);
}

@media (max-width: 820px) {
  .cards {
    grid-template-columns: 1fr;
  }
  .filter-bar {
    grid-template-columns: 1fr;
  }
  .plan-card {
    flex-wrap: wrap;
    align-items: flex-start;
  }
  .plan-card__actions {
    width: 100%;
    justify-content: flex-end;
  }
  .plan-form__row,
  .plan-form__row--3 {
    grid-template-columns: 1fr;
  }
}
</style>
