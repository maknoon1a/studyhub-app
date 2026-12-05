<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Check, Clock, Printer } from 'lucide-vue-next'
import { studyHubApi, type StudyPlanItem } from '@/api/studyHub'
import type { PackageSummary } from '@/schemas/package.schema'
import { useCoursesStore } from '@/stores/courses'
import { parseApiError } from '@/utils/apiError'
import { persen, tanggal } from '@/utils/format'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppButton from '@/components/ui/AppButton.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import LogoMark from '@/components/ui/LogoMark.vue'

interface ChecklistGroup {
  key: string
  title: string
  subtitle?: string
  showItemDate: boolean
  items: StudyPlanItem[]
  totalMinutes: number
}

const route = useRoute()
const router = useRouter()
const coursesStore = useCoursesStore()

const loading = ref(true)
const error = ref('')
const plans = ref<StudyPlanItem[]>([])
const packages = ref<PackageSummary[]>([])

const courseFilter = ref<string>(typeof route.query.course === 'string' && route.query.course ? route.query.course.toUpperCase() : 'all')
const includeCompleted = ref<boolean>(route.query.status !== 'pending')
const onlyCompleted = ref<boolean>(route.query.status === 'done')
const showNotes = ref(true)
const showScoreBox = ref(true)

function offsetIsoDate(offsetDays: number): string {
  const d = new Date()
  d.setDate(d.getDate() + offsetDays)
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function formatGroupDateHeading(isoDate: string): string {
  const dt = new Date(`${isoDate}T00:00:00`)
  if (Number.isNaN(dt.getTime())) return isoDate
  return dt.toLocaleDateString('en-US', {
    weekday: 'long',
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  })
}

function formatShortDate(isoDate: string): string {
  const dt = new Date(`${isoDate}T00:00:00`)
  if (Number.isNaN(dt.getTime())) return isoDate
  return dt.toLocaleDateString('en-US', {
    weekday: 'short',
    month: 'short',
    day: 'numeric',
  })
}

function normalizePlans(raw: unknown): StudyPlanItem[] {
  if (!Array.isArray(raw)) return []
  return raw
    .filter((item): item is Record<string, unknown> => Boolean(item && typeof item === 'object'))
    .map((item) => {
      const parsedOrder =
        typeof item.order === 'number' && Number.isFinite(item.order) ? item.order : undefined
      return {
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
        order: parsedOrder,
        createdAt: String(item.createdAt ?? new Date().toISOString()),
      }
    })
    .filter((item) => item.id && item.date && item.packageId)
}

function defaultPlanCompare(a: StudyPlanItem, b: StudyPlanItem): number {
  return (
    a.date.localeCompare(b.date) ||
    (a.startTime ?? '99:99').localeCompare(b.startTime ?? '99:99') ||
    a.createdAt.localeCompare(b.createdAt)
  )
}

function sortGroupItems(items: StudyPlanItem[], groupKey: string): StudyPlanItem[] {
  const hasCustomOrder = items.some((i) => typeof i.order === 'number')
  if (!hasCustomOrder) {
    const sorted = [...items].sort(defaultPlanCompare)
    return groupKey === 'done' ? sorted.reverse() : sorted
  }
  return [...items].sort((a, b) => {
    const aHas = typeof a.order === 'number'
    const bHas = typeof b.order === 'number'
    if (aHas && bHas && a.order !== b.order) return a.order! - b.order!
    if (aHas !== bHas) return aHas ? -1 : 1
    const cmp = defaultPlanCompare(a, b)
    return groupKey === 'done' ? -cmp : cmp
  })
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
    plans.value = normalizePlans(prefs.study_plan)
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

const courseOptions = computed(() => {
  const codes = new Set(plans.value.map((p) => p.course))
  return ['all', ...Array.from(codes).sort()]
})

const today = computed(() => offsetIsoDate(0))
const tomorrow = computed(() => offsetIsoDate(1))
const printedDate = computed(() => tanggal(new Date().toISOString()))

const visiblePlans = computed(() =>
  plans.value.filter((item) => {
    if (courseFilter.value !== 'all' && item.course !== courseFilter.value) return false
    if (onlyCompleted.value) return item.done
    if (!includeCompleted.value && item.done) return false
    return true
  }),
)

function sumMinutes(items: StudyPlanItem[]): number {
  return items.reduce((acc, item) => acc + (packageMap.value.get(item.packageId)?.suggestedMinutes ?? 0), 0)
}

const groupedPlans = computed<ChecklistGroup[]>(() => {
  const overdue: StudyPlanItem[] = []
  const forToday: StudyPlanItem[] = []
  const forTomorrow: StudyPlanItem[] = []
  const futureByDate = new Map<string, StudyPlanItem[]>()
  const completed: StudyPlanItem[] = []

  for (const item of visiblePlans.value) {
    if (item.done) {
      completed.push(item)
    } else if (item.date < today.value) {
      overdue.push(item)
    } else if (item.date === today.value) {
      forToday.push(item)
    } else if (item.date === tomorrow.value) {
      forTomorrow.push(item)
    } else {
      const bucket = futureByDate.get(item.date)
      if (bucket) bucket.push(item)
      else futureByDate.set(item.date, [item])
    }
  }

  const groups: ChecklistGroup[] = []
  if (overdue.length > 0) {
    const sorted = sortGroupItems(overdue, 'overdue')
    groups.push({
      key: 'overdue',
      title: 'Overdue',
      showItemDate: true,
      items: sorted,
      totalMinutes: sumMinutes(sorted),
    })
  }
  if (forToday.length > 0) {
    const sorted = sortGroupItems(forToday, 'today')
    groups.push({
      key: 'today',
      title: 'Today',
      subtitle: formatShortDate(today.value),
      showItemDate: false,
      items: sorted,
      totalMinutes: sumMinutes(sorted),
    })
  }
  if (forTomorrow.length > 0) {
    const sorted = sortGroupItems(forTomorrow, 'tomorrow')
    groups.push({
      key: 'tomorrow',
      title: 'Tomorrow',
      subtitle: formatShortDate(tomorrow.value),
      showItemDate: false,
      items: sorted,
      totalMinutes: sumMinutes(sorted),
    })
  }

  const sortedFutureDates = Array.from(futureByDate.keys()).sort((a, b) => a.localeCompare(b))
  for (const dateStr of sortedFutureDates) {
    const items = futureByDate.get(dateStr) ?? []
    if (items.length > 0) {
      const key = `date-${dateStr}`
      const sorted = sortGroupItems(items, key)
      groups.push({
        key,
        title: formatGroupDateHeading(dateStr),
        showItemDate: false,
        items: sorted,
        totalMinutes: sumMinutes(sorted),
      })
    }
  }

  if (completed.length > 0) {
    const sorted = sortGroupItems(completed, 'done')
    groups.push({
      key: 'done',
      title: 'Completed',
      showItemDate: true,
      items: sorted,
      totalMinutes: sumMinutes(sorted),
    })
  }

  return groups
})

const totalSessions = computed(() => visiblePlans.value.length)
const doneSessions = computed(() => visiblePlans.value.filter((p) => p.done).length)
const totalEstimatedMinutes = computed(() => sumMinutes(visiblePlans.value))

function formatDuration(mins: number): string {
  if (mins <= 0) return ''
  const h = Math.floor(mins / 60)
  const m = mins % 60
  if (h === 0) return `${m}m`
  if (m === 0) return `${h}h`
  return `${h}h ${m}m`
}

function formatTimeRange(item: StudyPlanItem): string {
  if (item.startTime && item.endTime) return `${item.startTime}–${item.endTime}`
  if (item.startTime) return item.startTime
  return ''
}

function goBack() {
  void router.push({ name: 'study-plan' })
}

function triggerPrint() {
  window.print()
}
</script>

<template>
  <div class="print-page">
    <!-- Screen-only toolbar -->
    <header class="print-toolbar no-print">
      <div class="print-toolbar__inner">
        <div class="print-toolbar__left">
          <AppButton size="sm" variant="secondary" :icon="ArrowLeft" @click="goBack">
            Back to Study Plan
          </AppButton>

          <label class="tb-select">
            <span>Course</span>
            <select v-model="courseFilter" aria-label="Filter course">
              <option v-for="code in courseOptions" :key="code" :value="code">
                {{ code === 'all' ? 'All courses' : code }}
              </option>
            </select>
          </label>
        </div>

        <div class="print-toolbar__right">
          <label class="tb-check">
            <input
              v-model="includeCompleted"
              type="checkbox"
              class="selection-checkbox"
              :disabled="onlyCompleted"
            />
            <span>Include completed</span>
          </label>
          <label class="tb-check">
            <input v-model="showNotes" type="checkbox" class="selection-checkbox" />
            <span>Show notes</span>
          </label>
          <label class="tb-check">
            <input v-model="showScoreBox" type="checkbox" class="selection-checkbox" />
            <span>Score column</span>
          </label>
          <AppButton
            size="sm"
            :icon="Printer"
            :disabled="loading || groupedPlans.length === 0"
            @click="triggerPrint"
          >
            Print / Save PDF
          </AppButton>
        </div>
      </div>
    </header>

    <main class="sheet-wrap">
      <LoadingState v-if="loading" label="Preparing checklist…" />
      <AppAlert v-else-if="error" tone="error" title="Could not load study plan">
        <p>{{ error }}</p>
      </AppAlert>

      <article v-else class="sheet">
        <!-- Document header -->
        <header class="doc-head">
          <div class="doc-head__brand">
            <LogoMark :size="30" />
            <div>
              <h1 class="doc-head__title">Study Plan Checklist</h1>
              <p class="doc-head__sub">
                {{ courseFilter === 'all' ? 'All courses' : `Course: ${courseFilter}` }}
                · Printed {{ printedDate }}
              </p>
            </div>
          </div>

          <dl class="doc-summary">
            <div>
              <dt>Sessions</dt>
              <dd>{{ totalSessions }}</dd>
            </div>
            <div>
              <dt>Completed</dt>
              <dd>{{ doneSessions }} / {{ totalSessions }}</dd>
            </div>
            <div v-if="totalEstimatedMinutes > 0">
              <dt>Est. Time</dt>
              <dd>{{ formatDuration(totalEstimatedMinutes) }}</dd>
            </div>
          </dl>
        </header>

        <div v-if="groupedPlans.length === 0" class="empty-print">
          No study sessions match the selected filters.
        </div>

        <div v-else class="groups">
          <section v-for="group in groupedPlans" :key="group.key" class="group">
            <header class="group__head">
              <div class="group__titles">
                <h2 class="group__title">{{ group.title }}</h2>
                <span v-if="group.subtitle" class="group__sub">{{ group.subtitle }}</span>
              </div>
              <span class="group__meta">
                {{ group.items.length }} {{ group.items.length === 1 ? 'session' : 'sessions' }}
                <template v-if="group.totalMinutes > 0"> · ~{{ formatDuration(group.totalMinutes) }}</template>
              </span>
            </header>

            <ul class="checklist">
              <li
                v-for="(item, idx) in group.items"
                :key="item.id"
                class="cl-row"
                :class="{ 'cl-row--done': item.done }"
              >
                <span class="cl-box" :class="{ 'cl-box--checked': item.done }" aria-hidden="true">
                  <Check v-if="item.done" :size="13" :stroke-width="2.75" />
                </span>

                <span class="cl-idx">{{ idx + 1 }}.</span>

                <div class="cl-body">
                  <div class="cl-title">
                    {{ packageMap.get(item.packageId)?.title ?? item.packageTitle }}
                  </div>
                  <div class="cl-meta">
                    <span class="cl-pill">
                      {{ item.course }} · {{ coursesStore.sectionLabel(item.course, item.section) }}
                    </span>
                    <span v-if="group.showItemDate || formatTimeRange(item)" class="cl-when">
                      <Clock :size="11" :stroke-width="2" aria-hidden="true" />
                      <template v-if="group.showItemDate">{{ tanggal(`${item.date}T00:00:00`) }}</template>
                      <template v-if="group.showItemDate && formatTimeRange(item)"> · </template>
                      <template v-if="formatTimeRange(item)">{{ formatTimeRange(item) }}</template>
                    </span>
                    <span v-if="packageMap.get(item.packageId)" class="cl-stats">
                      {{ packageMap.get(item.packageId)!.questionCount }} Qs ·
                      {{ packageMap.get(item.packageId)!.suggestedMinutes }} min
                    </span>
                    <span
                      v-if="packageMap.get(item.packageId)?.bestScorePercent !== null && packageMap.get(item.packageId)?.bestScorePercent !== undefined"
                      class="cl-best"
                    >
                      Best {{ persen(packageMap.get(item.packageId)!.bestScorePercent) }}
                    </span>
                  </div>
                  <p v-if="showNotes && item.note" class="cl-note">
                    Note: {{ item.note }}
                  </p>
                </div>

                <div v-if="showScoreBox" class="cl-score">
                  <span class="cl-score__label">Score</span>
                  <span class="cl-score__line">_____ %</span>
                </div>
              </li>
            </ul>
          </section>
        </div>

        <footer v-if="groupedPlans.length > 0" class="doc-foot">
          <span>Study Hub · Practice Workspace</span>
          <span>Checklist Progress: _____ / {{ totalSessions }} completed</span>
        </footer>
      </article>
    </main>
  </div>
</template>

<style scoped>
.print-page {
  min-height: 100dvh;
  background: var(--bg-page);
}
.print-toolbar {
  position: sticky;
  top: 0;
  z-index: 20;
  background: var(--bg-surface);
  border-bottom: 1px solid var(--border-default);
}
.print-toolbar__inner {
  max-width: 960px;
  margin: 0 auto;
  padding: 10px 20px;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}
.print-toolbar__left,
.print-toolbar__right {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 12px;
}
.tb-select {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}
.tb-select select {
  height: 36px;
  padding: 0 10px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  color: var(--text-primary);
  font-size: 13px;
  font-weight: 600;
}
.tb-check {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary);
  cursor: pointer;
}
.sheet-wrap {
  max-width: 840px;
  margin: 24px auto 48px;
  padding: 0 16px;
}
.sheet {
  background: #ffffff;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-lg);
  box-shadow: var(--shadow-1);
  padding: 32px 36px;
  color: #18212f;
}
.doc-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 16px;
  padding-bottom: 16px;
  border-bottom: 2px solid #1d4170;
  margin-bottom: 22px;
}
.doc-head__brand {
  display: flex;
  align-items: center;
  gap: 12px;
}
.doc-head__title {
  font-size: 20px;
  line-height: 26px;
  font-weight: 800;
  color: #10264b;
  letter-spacing: -0.02em;
}
.doc-head__sub {
  font-size: 12.5px;
  color: #4e5667;
  margin-top: 2px;
}
.doc-summary {
  display: flex;
  align-items: center;
  gap: 18px;
  margin: 0;
  padding: 8px 14px;
  border: 1px solid #d6dae1;
  border-radius: 8px;
  background: #f8fafc;
}
.doc-summary > div {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
}
.doc-summary dt {
  font-size: 10.5px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: #626b7c;
}
.doc-summary dd {
  margin: 0;
  font-size: 14px;
  font-weight: 800;
  color: #1a1f2b;
  font-variant-numeric: tabular-nums;
}
.empty-print {
  padding: 40px 16px;
  text-align: center;
  color: #626b7c;
  font-size: 14px;
}
.groups {
  display: flex;
  flex-direction: column;
  gap: 20px;
}
.group {
  display: flex;
  flex-direction: column;
  gap: 8px;
}
.group__head {
  display: flex;
  align-items: baseline;
  justify-content: space-between;
  gap: 12px;
  padding: 5px 10px;
  border-radius: 6px;
  background: #eef3f9;
  border-left: 3.5px solid #255087;
  break-after: avoid;
}
.group__titles {
  display: flex;
  align-items: baseline;
  gap: 8px;
}
.group__title {
  font-size: 13.5px;
  font-weight: 800;
  color: #10264b;
}
.group__sub {
  font-size: 12px;
  font-weight: 600;
  color: #4e5667;
}
.group__meta {
  font-size: 11.5px;
  font-weight: 700;
  color: #255087;
  white-space: nowrap;
}
.checklist {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}
.cl-row {
  display: flex;
  align-items: flex-start;
  gap: 10px;
  padding: 9px 6px;
  border-bottom: 1px solid #e2e8f0;
  break-inside: avoid;
}
.cl-row:last-child {
  border-bottom: 0;
}
.cl-row--done .cl-title {
  text-decoration: line-through;
  color: #626b7c;
}
.cl-box {
  flex: none;
  margin-top: 2px;
  width: 17px;
  height: 17px;
  border: 1.75px solid #1a1f2b;
  border-radius: 3.5px;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  background: #ffffff;
  color: #ffffff;
}
.cl-box--checked {
  background: #16794a;
  border-color: #16794a;
}
.cl-idx {
  flex: none;
  min-width: 18px;
  margin-top: 1px;
  font-size: 12px;
  font-weight: 700;
  color: #626b7c;
  font-variant-numeric: tabular-nums;
}
.cl-body {
  flex: 1 1 auto;
  min-width: 0;
}
.cl-title {
  font-size: 13.5px;
  line-height: 19px;
  font-weight: 700;
  color: #1a1f2b;
}
.cl-meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
  margin-top: 3px;
  font-size: 11.5px;
  color: #4e5667;
}
.cl-pill {
  display: inline-block;
  padding: 1px 6px;
  border: 1px solid #cbd5e1;
  border-radius: 4px;
  font-size: 10.5px;
  font-weight: 700;
  color: #1d4170;
  background: #f8fafc;
}
.cl-when {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  font-weight: 600;
}
.cl-best {
  font-weight: 700;
  color: #16794a;
}
.cl-note {
  margin-top: 4px;
  font-size: 11.5px;
  color: #4e5667;
  font-style: italic;
}
.cl-score {
  flex: none;
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  justify-content: center;
  min-width: 72px;
  padding-top: 1px;
}
.cl-score__label {
  font-size: 10px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: #626b7c;
}
.cl-score__line {
  font-size: 12px;
  font-weight: 600;
  color: #4e5667;
  margin-top: 2px;
  white-space: nowrap;
}
.doc-foot {
  margin-top: 22px;
  padding-top: 12px;
  border-top: 1px solid #cbd5e1;
  display: flex;
  align-items: center;
  justify-content: space-between;
  font-size: 11.5px;
  font-weight: 600;
  color: #626b7c;
}

@media print {
  @page {
    size: A4 portrait;
    margin: 11mm 12mm;
  }
  .print-page {
    min-height: auto;
    background: #ffffff;
  }
  .no-print {
    display: none !important;
  }
  .sheet-wrap {
    max-width: none;
    margin: 0;
    padding: 0;
  }
  .sheet {
    border: 0;
    border-radius: 0;
    box-shadow: none;
    padding: 0;
    -webkit-print-color-adjust: exact;
    print-color-adjust: exact;
  }
}
</style>
