<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import {
  BookOpen,
  Calculator,
  Clock,
  Download,
  History,
  PauseCircle,
  Play,
  RotateCcw,
  Shuffle,
  Trash2,
} from 'lucide-vue-next'
import type { CourseConfig, CourseSection } from '@/config/courses.config'
import type { PackageDetail } from '@/schemas/package.schema'
import type { Attempt, AttemptConfig } from '@/schemas/attempt.schema'
import { DIFFICULTY_LABEL, QUESTION_TYPE_LABEL, type QuestionType } from '@/schemas/question.schema'
import { studyHubApi } from '@/api/studyHub'
import { computeTryoutScoreForAttempt } from '@/domain/toeflScoring'
import { isOptionalEssay } from '@/domain/grading'
import { useToast } from '@/composables/useToast'
import { parseApiError } from '@/utils/apiError'
import { angka, durasi, persen, tanggalJam } from '@/utils/format'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppModal from '@/components/ui/AppModal.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import PdfExportModal from '@/components/quiz/PdfExportModal.vue'
import ScoreTrendChart from '@/components/quiz/ScoreTrendChart.vue'

const props = defineProps<{
  pkg: PackageDetail
  course: CourseConfig
  section: CourseSection
}>()

const router = useRouter()
const toast = useToast()

const PRESETS: (number | null)[] = [null, 15, 30, 45, 60, 90, 120]
const DIFFICULTY_TONE = { easy: 'success', medium: 'warning', hard: 'error' } as const

const timerMode = ref<'preset' | 'custom'>('preset')
const selectedPreset = ref<number | null>(props.pkg.suggestedMinutes)
const customMinutes = ref<number>(props.pkg.suggestedMinutes)

const toggles = reactive({
  shuffleQuestions: false,
  shuffleOptions: false,
  allowPause: false,
  showCalculator: false,
  openBook: false,
})

const attempts = ref<Attempt[]>([])
const loadingHistory = ref(true)
const starting = ref(false)
const startError = ref('')
const pdfModalOpen = ref(false)
const resetTargetId = ref<string | null>(null)
const resetModalOpen = ref(false)
const resettingAttempt = ref(false)

const prefKey = computed(() => `prep:${props.pkg.id}`)

function applySavedPrefs(raw: unknown) {
  if (!raw || typeof raw !== 'object') return
  const p = raw as Partial<AttemptConfig>
  if (p.timerMinutes === null) {
    timerMode.value = 'preset'
    selectedPreset.value = null
  } else if (typeof p.timerMinutes === 'number' && p.timerMinutes >= 1 && p.timerMinutes <= 300) {
    if (PRESETS.includes(p.timerMinutes)) {
      timerMode.value = 'preset'
      selectedPreset.value = p.timerMinutes
    } else {
      timerMode.value = 'custom'
      customMinutes.value = p.timerMinutes
    }
  }
  if (typeof p.shuffleQuestions === 'boolean') toggles.shuffleQuestions = p.shuffleQuestions
  if (typeof p.shuffleOptions === 'boolean') toggles.shuffleOptions = p.shuffleOptions
  if (typeof p.allowPause === 'boolean') toggles.allowPause = p.allowPause
  if (typeof p.showCalculator === 'boolean') toggles.showCalculator = p.showCalculator
  if (typeof p.openBook === 'boolean' && props.pkg.allowOpenBook && props.pkg.cheatSheet) {
    toggles.openBook = p.openBook
  }
}

function initDefaultTimer() {
  if (PRESETS.includes(props.pkg.suggestedMinutes)) {
    timerMode.value = 'preset'
    selectedPreset.value = props.pkg.suggestedMinutes
  } else {
    timerMode.value = 'custom'
    customMinutes.value = props.pkg.suggestedMinutes
  }
}

onMounted(async () => {
  initDefaultTimer()
  try {
    const localRaw = localStorage.getItem(`studyhub:${prefKey.value}`)
    if (localRaw) applySavedPrefs(JSON.parse(localRaw))
  } catch {
    // ignore malformed local preference
  }

  try {
    const [prefs, list] = await Promise.all([
      studyHubApi.listPreferences().catch(() => ({}) as Record<string, unknown>),
      studyHubApi.listAttempts(props.pkg.id),
    ])
    if (prefs[prefKey.value]) applySavedPrefs(prefs[prefKey.value])
    attempts.value = list
  } finally {
    loadingHistory.value = false
  }
})

const effectiveMinutes = computed<number | null>(() => {
  if (timerMode.value === 'preset') return selectedPreset.value
  const n = Math.round(Number(customMinutes.value))
  if (!Number.isFinite(n)) return null
  return Math.min(300, Math.max(1, n))
})

const customInvalid = computed(() => {
  if (timerMode.value !== 'custom') return false
  const n = Number(customMinutes.value)
  return !Number.isInteger(n) || n < 1 || n > 300
})

const typeCounts = computed(() => {
  const order: QuestionType[] = ['fill_in_group', 'multiple_choice', 'true_false', 'essay']
  const counts: Record<QuestionType, number> = {
    fill_in_group: 0,
    multiple_choice: 0,
    true_false: 0,
    essay: 0,
  }
  for (const q of props.pkg.questions) counts[q.type]++
  return order.filter((t) => counts[t] > 0).map((t) => ({ type: t, count: counts[t] }))
})

const hasAutoGraded = computed(() => props.pkg.questions.some((q) => q.type !== 'essay'))
const optionalEssayCount = computed(() =>
  props.pkg.questions.filter((q) => isOptionalEssay(q, hasAutoGraded.value)).length,
)
const scoredEssayCount = computed(() =>
  props.pkg.questions.filter((q) => q.type === 'essay' && !isOptionalEssay(q, hasAutoGraded.value)).length,
)
const totalPoints = computed(() =>
  props.pkg.questions.reduce((s, q) => {
    if (isOptionalEssay(q, hasAutoGraded.value)) return s
    return s + q.points
  }, 0),
)
const inProgressAttempt = computed(() => attempts.value.find((a) => a.status === 'IN_PROGRESS') ?? null)
const submittedAttempts = computed(() => attempts.value.filter((a) => a.status === 'SUBMITTED'))

function shuffle<T>(arr: T[]): T[] {
  const copy = [...arr]
  for (let i = copy.length - 1; i > 0; i--) {
    const j = Math.floor(Math.random() * (i + 1))
    ;[copy[i], copy[j]] = [copy[j]!, copy[i]!]
  }
  return copy
}

function selectPreset(val: number | null) {
  timerMode.value = 'preset'
  selectedPreset.value = val
}

function selectCustom() {
  timerMode.value = 'custom'
  if (!customMinutes.value || customMinutes.value < 1) {
    customMinutes.value = props.pkg.suggestedMinutes
  }
}

async function startAttempt() {
  if (customInvalid.value) return
  starting.value = true
  startError.value = ''

  const config: AttemptConfig = {
    timerMinutes: effectiveMinutes.value,
    shuffleQuestions: toggles.shuffleQuestions,
    shuffleOptions: toggles.shuffleOptions,
    allowPause: toggles.allowPause,
    showCalculator: toggles.showCalculator,
    openBook: !!(props.pkg.allowOpenBook && props.pkg.cheatSheet && toggles.openBook),
  }

  // Remember last choice per package locally & on backend
  try {
    localStorage.setItem(`studyhub:${prefKey.value}`, JSON.stringify(config))
    void studyHubApi.putPreference(prefKey.value, config).catch(() => undefined)
  } catch {
    // ignore storage errors
  }

  const baseIds = props.pkg.questions.map((q) => q.id)
  const questionOrder = config.shuffleQuestions ? shuffle(baseIds) : baseIds
  const optionOrders: Record<string, string[]> = {}
  for (const q of props.pkg.questions) {
    if (q.type === 'multiple_choice') {
      const optIds = q.options.map((o) => o.id)
      optionOrders[q.id] = config.shuffleOptions ? shuffle(optIds) : optIds
    }
  }

  try {
    const created = await studyHubApi.createAttempt({
      packageId: props.pkg.id,
      questionOrder,
      optionOrders,
      config,
      timerMinutes: config.timerMinutes,
    })
    await router.push({ name: 'take', params: { attemptId: created.id } })
  } catch (e) {
    startError.value = parseApiError(e, 'Failed to start a new attempt.').message
  } finally {
    starting.value = false
  }
}

function onDownloadPdf() {
  pdfModalOpen.value = true
}

function askResetAttempt(attemptId: string) {
  resetTargetId.value = attemptId
  resetModalOpen.value = true
}

async function confirmResetAttempt() {
  if (!resetTargetId.value || resettingAttempt.value) return
  resettingAttempt.value = true
  try {
    const id = resetTargetId.value
    await studyHubApi.deleteAttempt(id)
    try {
      localStorage.removeItem(`studyhub:draft:${id}`)
      localStorage.removeItem(`studyhub:lock:${id}`)
    } catch {
      // ignore storage errors
    }
    attempts.value = attempts.value.filter((a) => a.id !== id)
    resetModalOpen.value = false
    resetTargetId.value = null
    toast.success('In-progress session reset.')
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to reset session.').message)
  } finally {
    resettingAttempt.value = false
  }
}

function scorePct(a: Attempt): string {
  if (a.scoreEarned === null || !a.scoreMax) return '-'
  return persen((a.scoreEarned / a.scoreMax) * 100)
}
</script>

<template>
  <PageHeader :title="pkg.title">
    <template #badge>
      <AppBadge :tone="DIFFICULTY_TONE[pkg.difficulty]" :label="DIFFICULTY_LABEL[pkg.difficulty]" />
    </template>
    <template #actions>
      <AppButton variant="secondary" :icon="Download" @click="onDownloadPdf">PDF</AppButton>
      <template v-if="inProgressAttempt">
        <AppButton
          variant="secondary"
          :icon="Trash2"
          @click="askResetAttempt(inProgressAttempt.id)"
        >
          Reset Session
        </AppButton>
        <AppButton
          :icon="RotateCcw"
          :to="{ name: 'take', params: { attemptId: inProgressAttempt.id } }"
        >
          Resume
        </AppButton>
      </template>
      <AppButton v-else :icon="Play" :loading="starting" loading-text="Starting…" :disabled="customInvalid" @click="startAttempt">
        Start
      </AppButton>
    </template>
  </PageHeader>

  <AppAlert v-if="inProgressAttempt" tone="info" title="You have an in-progress session">
    <p>Started {{ tanggalJam(inProgressAttempt.startedAt) }}.</p>
  </AppAlert>

  <AppAlert v-if="startError" tone="error" title="Could not start practice">
    {{ startError }}
  </AppAlert>

  <div class="prep-grid">
    <section class="panel card" aria-labelledby="detail-heading">
      <h2 id="detail-heading" class="t-h4">Package Overview</h2>
      <dl class="stats">
        <div>
          <dt>Questions</dt>
          <dd>{{ pkg.questions.length }}</dd>
        </div>
        <div>
          <dt>Points</dt>
          <dd>
            {{ angka(totalPoints) }}
            <span v-if="optionalEssayCount > 0" class="t-body-sm t-secondary">
              (+{{ optionalEssayCount }} optional essay{{ optionalEssayCount > 1 ? 's' : '' }})
            </span>
            <span v-else-if="scoredEssayCount > 0 && hasAutoGraded" class="t-body-sm t-secondary">
              (incl. {{ scoredEssayCount }} scored essay{{ scoredEssayCount > 1 ? 's' : '' }})
            </span>
          </dd>
        </div>
        <div>
          <dt>Suggested Time</dt>
          <dd>{{ pkg.suggestedMinutes }} min</dd>
        </div>
      </dl>

      <div class="block">
        <p class="block__label">Question types</p>
        <div class="chips">
          <AppBadge
            v-for="item in typeCounts"
            :key="item.type"
            tone="outline"
            :label="`${item.count} ${QUESTION_TYPE_LABEL[item.type]}`"
          />
        </div>
      </div>

      <div v-if="pkg.topics.length" class="block">
        <p class="block__label">Topics</p>
        <div class="chips">
          <AppBadge v-for="topic in pkg.topics" :key="topic" tone="outline" :label="topic" />
        </div>
      </div>

      <details class="rules-details">
        <summary>Scoring rules</summary>
        <ul>
          <li><strong>Fill in the Blank:</strong> partial credit per blank; commas and minus signs are auto-normalized.</li>
          <li><strong>Multiple Choice:</strong> multi-select questions are graded proportionally with penalties for wrong choices (min. 0).</li>
          <li><strong>True / False:</strong> scored 100% on your True or False choice; optional justification can be self-graded on the results page.</li>
          <li><strong>Essay:</strong> official UAS essays count toward the total score (self-graded against the rubric); bonus essays in mixed practice sets are optional and excluded from the total score.</li>
        </ul>
      </details>
    </section>

    <section class="panel card" aria-labelledby="config-heading">
      <h2 id="config-heading" class="t-h4">Session Settings</h2>

      <div class="block">
        <p class="block__label">
          <Clock :size="16" :stroke-width="1.75" aria-hidden="true" />
          Timer
        </p>
        <div class="preset-chips" role="group" aria-label="Timer duration">
          <button
            v-for="preset in PRESETS"
            :key="String(preset)"
            type="button"
            class="chip"
            :class="{ 'chip--active': timerMode === 'preset' && selectedPreset === preset }"
            :aria-pressed="timerMode === 'preset' && selectedPreset === preset"
            @click="selectPreset(preset)"
          >
            {{ preset === null ? 'No timer' : `${preset} min` }}
          </button>
          <button
            type="button"
            class="chip"
            :class="{ 'chip--active': timerMode === 'custom' }"
            :aria-pressed="timerMode === 'custom'"
            @click="selectCustom"
          >
            Custom
          </button>
        </div>
        <div v-if="timerMode === 'custom'" class="custom-timer">
          <label for="custom-minutes" class="t-body-sm">Custom duration (1–300 minutes)</label>
          <div class="custom-timer__row">
            <input
              id="custom-minutes"
              v-model.number="customMinutes"
              type="number"
              min="1"
              max="300"
              step="1"
              class="custom-timer__input"
            />
            <span class="t-body-sm t-secondary">minutes</span>
          </div>
          <p v-if="customInvalid" class="custom-timer__error">
            Enter a whole number between 1 and 300.
          </p>
        </div>
      </div>

      <div class="block">
        <p class="block__label">Options</p>
        <div class="toggles">
          <label class="toggle">
            <input v-model="toggles.shuffleQuestions" type="checkbox" class="selection-checkbox" />
            <Shuffle :size="16" :stroke-width="1.75" aria-hidden="true" />
            <span>Shuffle questions</span>
          </label>
          <label class="toggle">
            <input v-model="toggles.shuffleOptions" type="checkbox" class="selection-checkbox" />
            <Shuffle :size="16" :stroke-width="1.75" aria-hidden="true" />
            <span>Shuffle options</span>
          </label>
          <label class="toggle">
            <input v-model="toggles.allowPause" type="checkbox" class="selection-checkbox" />
            <PauseCircle :size="16" :stroke-width="1.75" aria-hidden="true" />
            <span>Allow pause</span>
          </label>
          <label class="toggle">
            <input v-model="toggles.showCalculator" type="checkbox" class="selection-checkbox" />
            <Calculator :size="16" :stroke-width="1.75" aria-hidden="true" />
            <span>Calculator</span>
          </label>
          <label v-if="pkg.allowOpenBook && pkg.cheatSheet" class="toggle">
            <input v-model="toggles.openBook" type="checkbox" class="selection-checkbox" />
            <BookOpen :size="16" :stroke-width="1.75" aria-hidden="true" />
            <span>Open book (formula sheet)</span>
          </label>
        </div>
      </div>

      <div class="start-row">
        <AppButton
          :icon="Play"
          :loading="starting"
          loading-text="Starting…"
          :disabled="customInvalid"
          block
          @click="startAttempt"
        >
          {{ inProgressAttempt ? 'Start New Session' : 'Start Practice' }}
        </AppButton>
      </div>
    </section>
  </div>

  <ScoreTrendChart v-if="submittedAttempts.length > 0" :attempts="submittedAttempts" />

  <section class="panel card" aria-labelledby="history-heading">
    <div class="card__head">
      <h2 id="history-heading" class="t-h4">
        <History :size="18" :stroke-width="1.75" aria-hidden="true" />
        Attempt History
      </h2>
      <span class="t-body-sm t-secondary">{{ submittedAttempts.length }} completed</span>
    </div>

    <p v-if="loadingHistory" class="t-body-sm t-secondary">Loading history…</p>
    <p v-else-if="attempts.length === 0" class="t-body-sm t-secondary">No attempts yet.</p>
    <ul v-else class="history-list">
      <li v-for="att in attempts" :key="att.id" class="history-item">
        <div class="history-item__main">
          <div class="history-item__top">
            <AppBadge
              :tone="att.status === 'SUBMITTED' ? 'success' : 'warning'"
              :label="att.status === 'SUBMITTED' ? 'Completed' : 'In Progress'"
            />
            <AppBadge
              v-if="computeTryoutScoreForAttempt(att, pkg)"
              :tone="computeTryoutScoreForAttempt(att, pkg)!.cefr.tone"
              :label="`TOEFL ${computeTryoutScoreForAttempt(att, pkg)!.projectedTotal} (${computeTryoutScoreForAttempt(att, pkg)!.cefr.code})`"
            />
            <AppBadge v-if="att.sourceAttemptId" tone="info" label="Retry missed" />
            <span class="t-body-sm t-secondary">{{ tanggalJam(att.startedAt) }}</span>
          </div>
          <p class="t-body-sm">
            <template v-if="att.status === 'SUBMITTED'">
              Score: <strong>{{ angka(att.scoreEarned ?? 0) }}/{{ angka(att.scoreMax ?? 0) }}</strong>
              ({{ scorePct(att) }}) · Duration {{ durasi(att.elapsedSeconds) }}
            </template>
            <template v-else>
              {{ att.questionOrder.length }} questions · saved {{ tanggalJam(att.updatedAt) }}
            </template>
          </p>
        </div>
        <div class="history-item__actions">
          <AppButton
            v-if="att.status === 'IN_PROGRESS'"
            size="sm"
            variant="secondary"
            :icon="Trash2"
            @click="askResetAttempt(att.id)"
          >
            Reset
          </AppButton>
          <AppButton
            size="sm"
            variant="secondary"
            :to="
              att.status === 'SUBMITTED'
                ? { name: 'result', params: { attemptId: att.id } }
                : { name: 'take', params: { attemptId: att.id } }
            "
          >
            {{ att.status === 'SUBMITTED' ? 'Review' : 'Resume' }}
          </AppButton>
        </div>
      </li>
    </ul>
  </section>

  <AppModal
    v-model:open="resetModalOpen"
    title="Reset this session?"
    description="All unsaved answers in this in-progress attempt will be cleared so you can start over."
    :busy="resettingAttempt"
  >
    <template #footer>
      <AppButton variant="secondary" :disabled="resettingAttempt" @click="resetModalOpen = false">
        Cancel
      </AppButton>
      <AppButton
        variant="destructive"
        :loading="resettingAttempt"
        loading-text="Resetting…"
        @click="confirmResetAttempt"
      >
        Reset Session
      </AppButton>
    </template>
  </AppModal>

  <PdfExportModal
    v-model:open="pdfModalOpen"
    :package-id="pkg.id"
    :package-title="pkg.title"
    default-mode="blank"
  />
</template>

<style scoped>
.prep-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-5);
  align-items: start;
}
.card {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
  padding: var(--space-6);
}
.card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
}
.card__head h2 {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
}
.stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-3);
  margin: 0;
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.stats dt {
  font-size: 12px;
  line-height: 16px;
  font-weight: 500;
  color: var(--text-secondary);
}
.stats dd {
  margin: 0;
  font-size: 20px;
  line-height: 28px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
.block {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.block__label {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  font-size: 14px;
  line-height: 20px;
  font-weight: 600;
  color: var(--text-primary);
}
.chips {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.rules-details {
  padding-top: var(--space-2);
  border-top: 1px solid var(--divider);
  font-size: 13px;
  line-height: 20px;
  color: var(--text-secondary);
}
.rules-details summary {
  font-weight: 600;
  color: var(--text-secondary);
  cursor: pointer;
}
.rules-details ul {
  margin: var(--space-2) 0 0;
  padding-left: var(--space-5);
}
.rules-details li + li {
  margin-top: 4px;
}
.preset-chips {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.chip {
  min-height: 38px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-full);
  background: var(--bg-surface);
  font-size: 14px;
  font-weight: 600;
  color: var(--text-secondary);
  transition:
    background-color 120ms ease,
    border-color 120ms ease,
    color 120ms ease;
}
.chip:hover {
  border-color: var(--action-primary);
  color: var(--action-primary);
}
.chip--active {
  background: var(--action-primary);
  border-color: var(--action-primary);
  color: var(--text-on-primary);
}
.chip--active:hover {
  color: var(--text-on-primary);
  background: var(--action-primary-hover);
}
.custom-timer {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  margin-top: var(--space-2);
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.custom-timer__row {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}
.custom-timer__input {
  width: 112px;
  height: 40px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  font-weight: 600;
}
.custom-timer__error {
  font-size: 13px;
  color: var(--error);
}
.toggles {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.toggle {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-height: 40px;
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--divider);
  border-radius: var(--radius-md);
  font-size: 14px;
  line-height: 20px;
  cursor: pointer;
}
.toggle:hover {
  background: var(--bg-page);
}
.toggle svg {
  flex: none;
  color: var(--text-secondary);
}
.start-row {
  margin-top: var(--space-1);
}
.history-list {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 0;
  list-style: none;
}
.history-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-3) 0;
  border-top: 1px solid var(--divider);
}
.history-item:first-child {
  border-top: 0;
  padding-top: 0;
}
.history-item__main {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}
.history-item__top {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex-wrap: wrap;
}
.history-item__actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
}
@media (max-width: 960px) {
  .prep-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
@media (max-width: 640px) {
  .card {
    padding: var(--space-4);
  }
  .stats {
    grid-template-columns: repeat(3, minmax(0, 1fr));
    padding: var(--space-3);
  }
}
</style>
