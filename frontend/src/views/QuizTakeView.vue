<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { onBeforeRouteLeave, useRoute, useRouter } from 'vue-router'
import {
  ArrowLeft,
  BookOpen,
  Calculator,
  Check,
  ChevronLeft,
  ChevronRight,
  Flag,
  LayoutGrid,
  LogOut,
  NotebookPen,
  Play,
  Send,
} from 'lucide-vue-next'
import { studyHubApi } from '@/api/studyHub'
import type { AnswerValue, Attempt } from '@/schemas/attempt.schema'
import type { PackageDetail } from '@/schemas/package.schema'
import { DIFFICULTY_LABEL, QUESTION_TYPE_LABEL, type Question } from '@/schemas/question.schema'
import {
  asEssayAnswer,
  asFigAnswer,
  asMcAnswer,
  asTfAnswer,
  getQuestionAnswerState,
  gradeAttempt,
  isOptionalEssay,
} from '@/domain/grading'
import { computeTimerSnapshot, resumeTimerState } from '@/domain/timer'
import { useCoursesStore } from '@/stores/courses'
import { useToast } from '@/composables/useToast'
import { useAttemptLock } from '@/composables/useAttemptLock'
import { parseApiError } from '@/utils/apiError'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppModal from '@/components/ui/AppModal.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import RichContent from '@/components/content/RichContent.vue'
import MediaViewer from '@/components/content/MediaViewer.vue'
import ExamTimer from '@/components/quiz/ExamTimer.vue'
import MultipleChoiceQuestion from '@/components/quiz/MultipleChoiceQuestion.vue'
import TrueFalseQuestion from '@/components/quiz/TrueFalseQuestion.vue'
import FillInGroupQuestion from '@/components/quiz/FillInGroupQuestion.vue'
import EssayQuestion from '@/components/quiz/EssayQuestion.vue'
import QuestionNavigator, { type NavSlot } from '@/components/quiz/QuestionNavigator.vue'
import TakeToolDrawer, { type DrawerToolTab } from '@/components/quiz/TakeToolDrawer.vue'

const route = useRoute()
const router = useRouter()
const coursesStore = useCoursesStore()
const toast = useToast()

const attemptId = computed(() => String(route.params.attemptId))
const lock = useAttemptLock(attemptId)

const loading = ref(true)
const loadError = ref('')
const attempt = ref<Attempt | null>(null)
const pkg = ref<PackageDetail | null>(null)

const currentIndex = ref(0)
const answers = ref<Record<string, AnswerValue>>({})
const flags = ref<string[]>([])
const scratchpad = ref<Record<string, string>>({})
const endsAt = ref<string | null>(null)
const pausedAt = ref<string | null>(null)
const totalPausedMs = ref(0)
const revision = ref(1)

const saveState = ref<'idle' | 'saving' | 'saved' | 'error'>('idle')
const remoteConflict = ref(false)
const showTfValidation = ref(false)

const drawerOpen = ref(false)
const drawerTab = ref<DrawerToolTab>('scratchpad')
const mobileNavOpen = ref(false)
const submitModalOpen = ref(false)
const timeUpModalOpen = ref(false)
const submitting = ref(false)
const leaveModalOpen = ref(false)
const leaving = ref(false)
const allowLeave = ref(false)
const pendingLeavePath = ref<string | null>(null)

const mcRef = ref<InstanceType<typeof MultipleChoiceQuestion> | null>(null)
const tfRef = ref<InstanceType<typeof TrueFalseQuestion> | null>(null)

let saveTimer: ReturnType<typeof setTimeout> | null = null
let saveInFlight = false
let saveQueued = false
let saveQueuedForce = false
let activeSavePromise: Promise<void> | null = null
const draftKey = computed(() => `studyhub:draft:${attemptId.value}`)

interface LocalDraft {
  revision: number
  updatedAt: number
  currentIndex: number
  answers: Record<string, AnswerValue>
  flags: string[]
  scratchpad: Record<string, string>
}

const orderedQuestions = computed<Question[]>(() => {
  if (!pkg.value || !attempt.value) return []
  const byId = new Map(pkg.value.questions.map((q) => [q.id, q]))
  const list = attempt.value.questionOrder
    .map((id) => byId.get(id))
    .filter((q): q is Question => !!q)
  return list.length ? list : pkg.value.questions
})

const currentQuestion = computed<Question | null>(
  () => orderedQuestions.value[currentIndex.value] ?? null,
)

const navSlots = computed<NavSlot[]>(() =>
  orderedQuestions.value.map((q, index) => ({
    id: q.id,
    index,
    state: getQuestionAnswerState(q, answers.value[q.id]),
    flagged: flags.value.includes(q.id),
  })),
)

const currentSlot = computed(() => navSlots.value[currentIndex.value] ?? null)

const hasAutoGraded = computed(() => orderedQuestions.value.some((q) => q.type !== 'essay'))

const unansweredRequiredSlots = computed(() =>
  navSlots.value.filter((s) => {
    const q = orderedQuestions.value[s.index]
    return s.state === 'unanswered' && (!q || !isOptionalEssay(q, hasAutoGraded.value))
  }),
)
const optionalEssayCount = computed(
  () => orderedQuestions.value.filter((q) => isOptionalEssay(q, hasAutoGraded.value)).length,
)
const scoredEssayCount = computed(
  () =>
    orderedQuestions.value.filter((q) => q.type === 'essay' && !isOptionalEssay(q, hasAutoGraded.value))
      .length,
)
const hasSelfGradeItems = computed(
  () => orderedQuestions.value.some((q) => q.type === 'essay' || q.type === 'true_false'),
)
const partialSlots = computed(() => navSlots.value.filter((s) => s.state === 'partial'))
const missingReasonSlots = computed(() => navSlots.value.filter((s) => s.state === 'missing_reason'))
const flaggedSlots = computed(() => navSlots.value.filter((s) => s.flagged))
const answeredSlots = computed(() => navSlots.value.filter((s) => s.state === 'answered'))

const statusBadgeInfo = computed(() => {
  const st = currentSlot.value?.state ?? 'unanswered'
  if (st === 'answered') return { tone: 'success' as const, label: 'Answered' }
  if (st === 'partial') return { tone: 'warning' as const, label: 'Partially answered' }
  if (st === 'missing_reason') return { tone: 'error' as const, label: 'Reason required' }
  return { tone: 'neutral' as const, label: 'Unanswered' }
})

const isPaused = computed(() => !!pausedAt.value)
const showConflictBanner = computed(() => lock.conflictDetected.value || remoteConflict.value)

function saveLocalDraft() {
  try {
    const payload: LocalDraft = {
      revision: revision.value,
      updatedAt: Date.now(),
      currentIndex: currentIndex.value,
      answers: answers.value,
      flags: flags.value,
      scratchpad: scratchpad.value,
    }
    localStorage.setItem(draftKey.value, JSON.stringify(payload))
  } catch {
    // ignore storage quota
  }
}

function clearLocalDraft() {
  try {
    localStorage.removeItem(draftKey.value)
  } catch {
    // ignore
  }
}

function currentElapsedSeconds(): number {
  if (!attempt.value) return 0
  const snap = computeTimerSnapshot({
    startedAt: attempt.value.startedAt,
    endsAt: endsAt.value,
    pausedAt: pausedAt.value,
    totalPausedMs: totalPausedMs.value,
    configuredMinutes: attempt.value.config.timerMinutes ?? null,
  })
  return Math.floor(snap.elapsedMs / 1000)
}

async function persistNow(forceOverwrite = false) {
  if (!attempt.value || attempt.value.status !== 'IN_PROGRESS') return
  if (!forceOverwrite && (!lock.ownsLock.value || remoteConflict.value)) return

  if (saveTimer) {
    clearTimeout(saveTimer)
    saveTimer = null
  }
  if (saveInFlight) {
    saveQueued = true
    if (forceOverwrite) saveQueuedForce = true
    return
  }

  saveInFlight = true
  saveState.value = 'saving'
  let run: Promise<void> | null = null
  run = (async () => {
    try {
      const updated = await studyHubApi.autosaveAttempt(attempt.value!.id, {
        expectedRevision: revision.value,
        forceOverwrite,
        currentIndex: currentIndex.value,
        answers: answers.value,
        flags: flags.value,
        scratchpad: scratchpad.value,
        endsAt: endsAt.value,
        pausedAt: pausedAt.value,
        totalPausedMs: totalPausedMs.value,
        elapsedSeconds: currentElapsedSeconds(),
      })
      revision.value = updated.revision
      remoteConflict.value = false
      saveState.value = 'saved'
      saveLocalDraft()
    } catch (e) {
      const info = parseApiError(e)
      if (info.status === 409) {
        remoteConflict.value = true
        saveState.value = 'error'
      } else {
        saveState.value = 'error'
      }
    } finally {
      saveInFlight = false
      if (activeSavePromise === run) activeSavePromise = null
      if (saveQueued && !remoteConflict.value) {
        const nextForce = saveQueuedForce
        saveQueued = false
        saveQueuedForce = false
        void persistNow(nextForce)
      } else {
        saveQueued = false
        saveQueuedForce = false
      }
    }
  })()
  activeSavePromise = run
  await run
}

function scheduleAutosave() {
  saveLocalDraft()
  if (!lock.ownsLock.value || remoteConflict.value) return
  if (saveTimer) clearTimeout(saveTimer)
  saveTimer = setTimeout(() => {
    void persistNow(false)
  }, 550)
}

async function load() {
  loading.value = true
  loadError.value = ''
  allowLeave.value = false
  leaveModalOpen.value = false
  pendingLeavePath.value = null
  try {
    const att = await studyHubApi.getAttempt(attemptId.value)
    if (att.status === 'SUBMITTED') {
      await router.replace({ name: 'result', params: { attemptId: att.id } })
      return
    }
    const p = await studyHubApi.getPackage(att.packageId)
    attempt.value = att
    pkg.value = p
    revision.value = att.revision
    const maxIdx = Math.max(0, orderedQuestions.value.length - 1)
    currentIndex.value = Math.min(att.currentIndex ?? 0, maxIdx)
    answers.value = { ...att.answers }
    flags.value = [...(att.flags ?? [])]
    scratchpad.value = { ...att.scratchpad }
    endsAt.value = att.endsAt
    pausedAt.value = att.pausedAt
    totalPausedMs.value = att.totalPausedMs ?? 0

    // Restore newer local draft if a quick refresh happened before debounced PATCH finished
    try {
      const rawDraft = localStorage.getItem(draftKey.value)
      if (rawDraft) {
        const draft = JSON.parse(rawDraft) as LocalDraft
        const serverUpdated = Date.parse(att.updatedAt)
        if (draft.revision >= att.revision && draft.updatedAt > serverUpdated) {
          answers.value = { ...answers.value, ...draft.answers }
          flags.value = draft.flags
          scratchpad.value = { ...scratchpad.value, ...draft.scratchpad }
          currentIndex.value = Math.min(draft.currentIndex, maxIdx)
          void persistNow(false)
        }
      }
    } catch {
      // ignore invalid local draft
    }

    document.title = `Practice: ${p.title} · Study Hub`
  } catch (e) {
    loadError.value = parseApiError(e, 'Failed to load practice session.').message
  } finally {
    loading.value = false
  }
}

async function takeOverSession() {
  lock.claimLock()
  remoteConflict.value = false
  await persistNow(true)
  toast.success('Session taken over in this tab.')
}

async function reloadFromServer() {
  clearLocalDraft()
  remoteConflict.value = false
  lock.claimLock()
  await load()
  toast.success('Reloaded latest progress from server.')
}

function updateAnswer(questionId: string, val: AnswerValue) {
  answers.value = { ...answers.value, [questionId]: val }
  scheduleAutosave()
}

function toggleFlag(questionId: string) {
  if (flags.value.includes(questionId)) {
    flags.value = flags.value.filter((id) => id !== questionId)
  } else {
    flags.value = [...flags.value, questionId]
  }
  void persistNow(false)
}

function updateScratchpad(text: string) {
  if (!currentQuestion.value) return
  scratchpad.value = { ...scratchpad.value, [currentQuestion.value.id]: text }
  scheduleAutosave()
}

function goTo(index: number) {
  if (index < 0 || index >= orderedQuestions.value.length) return
  currentIndex.value = index
  mobileNavOpen.value = false
  void persistNow(false)
  window.scrollTo({ top: 0, behavior: 'smooth' })
}

function openDrawer(tab: DrawerToolTab) {
  drawerTab.value = tab
  drawerOpen.value = true
}

function togglePause() {
  if (!attempt.value?.config.allowPause) return
  if (!pausedAt.value) {
    pausedAt.value = new Date().toISOString()
  } else {
    const resumed = resumeTimerState({
      endsAt: endsAt.value,
      pausedAt: pausedAt.value,
      totalPausedMs: totalPausedMs.value,
    })
    endsAt.value = resumed.endsAt
    pausedAt.value = null
    totalPausedMs.value = resumed.totalPausedMs
  }
  void persistNow(false)
}

function requestSubmit() {
  showTfValidation.value = true
  submitModalOpen.value = true
}

const backDestination = computed(() => {
  if (pkg.value) {
    const slug = coursesStore.findCourse(pkg.value.course)?.slug ?? pkg.value.course.toLowerCase()
    return {
      name: 'section-detail',
      params: { course: slug, section: pkg.value.section, packageId: pkg.value.id },
    }
  }
  return { name: 'dashboard' }
})

function requestLeave() {
  if (submitting.value || leaving.value) return
  pendingLeavePath.value = null
  leaveModalOpen.value = true
}

function cancelLeave() {
  if (leaving.value) return
  pendingLeavePath.value = null
  leaveModalOpen.value = false
}

async function confirmLeave() {
  if (leaving.value) return
  leaving.value = true
  try {
    if (attempt.value && attempt.value.status === 'IN_PROGRESS' && !showConflictBanner.value) {
      if (attempt.value.config.allowPause && !pausedAt.value) {
        pausedAt.value = new Date().toISOString()
      }
      saveLocalDraft()
      if (saveTimer) {
        clearTimeout(saveTimer)
        saveTimer = null
      }
      if (activeSavePromise) {
        await activeSavePromise
      }
      await persistNow(false)
    }
    lock.stop()
    allowLeave.value = true
    leaveModalOpen.value = false
    toast.success('Progress saved — you can continue anytime.')
    const target = pendingLeavePath.value
    pendingLeavePath.value = null
    if (target) {
      await router.push(target)
    } else {
      await router.push(backDestination.value)
    }
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to save progress before leaving.').message)
  } finally {
    leaving.value = false
  }
}

onBeforeRouteLeave((to) => {
  if (
    allowLeave.value ||
    submitting.value ||
    !attempt.value ||
    attempt.value.status !== 'IN_PROGRESS' ||
    to.name === 'result' ||
    to.name === 'login'
  ) {
    return true
  }
  pendingLeavePath.value = to.fullPath
  leaveModalOpen.value = true
  return false
})

async function finalizeSubmit(autoFromTimer = false) {
  if (!attempt.value || !pkg.value || submitting.value) return
  if (!autoFromTimer && missingReasonSlots.value.length > 0) {
    showTfValidation.value = true
    return
  }

  submitting.value = true
  try {
    const graded = gradeAttempt(orderedQuestions.value, answers.value, {})
    await studyHubApi.submitAttempt(attempt.value.id, {
      answers: answers.value,
      flags: flags.value,
      scratchpad: scratchpad.value,
      elapsedSeconds: currentElapsedSeconds(),
      scoreEarned: graded.scoreEarned,
      scoreMax: graded.scoreMax,
      scoreBreakdown: graded.breakdown,
    })
    clearLocalDraft()
    lock.stop()
    allowLeave.value = true
    submitModalOpen.value = false
    timeUpModalOpen.value = false
    toast.success(autoFromTimer ? 'Time is up — answers submitted automatically.' : 'Answers submitted.')
    await router.replace({ name: 'result', params: { attemptId: attempt.value.id } })
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to submit answers.').message)
  } finally {
    submitting.value = false
  }
}

function onTimerExpired() {
  if (submitting.value || attempt.value?.status !== 'IN_PROGRESS') return
  timeUpModalOpen.value = true
  void finalizeSubmit(true)
}

function isTypingTarget(el: EventTarget | null): boolean {
  if (!(el instanceof HTMLElement)) return false
  const tag = el.tagName
  return tag === 'INPUT' || tag === 'TEXTAREA' || tag === 'SELECT' || el.isContentEditable
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && drawerOpen.value) {
    event.preventDefault()
    drawerOpen.value = false
    return
  }
  if (
    submitModalOpen.value ||
    leaveModalOpen.value ||
    timeUpModalOpen.value ||
    mobileNavOpen.value ||
    drawerOpen.value ||
    isPaused.value
  ) {
    return
  }
  if (isTypingTarget(event.target)) return
  if (event.ctrlKey || event.metaKey || event.altKey) return

  if (event.key === 'ArrowRight') {
    event.preventDefault()
    goTo(currentIndex.value + 1)
  } else if (event.key === 'ArrowLeft') {
    event.preventDefault()
    goTo(currentIndex.value - 1)
  } else if (event.key === 'f' || event.key === 'F') {
    if (currentQuestion.value) {
      event.preventDefault()
      toggleFlag(currentQuestion.value.id)
    }
  } else if (/^[1-9]$/.test(event.key) && currentQuestion.value) {
    const idx = Number(event.key) - 1
    if (currentQuestion.value.type === 'multiple_choice') {
      event.preventDefault()
      mcRef.value?.selectByNumber(idx)
    } else if (currentQuestion.value.type === 'true_false' && idx < 2) {
      event.preventDefault()
      tfRef.value?.selectByNumber(idx)
    }
  }
}

function onBeforeUnload() {
  saveLocalDraft()
}

onMounted(() => {
  void load()
  window.addEventListener('keydown', onKeydown)
  window.addEventListener('beforeunload', onBeforeUnload)
})

onBeforeUnmount(() => {
  if (saveTimer) clearTimeout(saveTimer)
  window.removeEventListener('keydown', onKeydown)
  window.removeEventListener('beforeunload', onBeforeUnload)
})

watch(attemptId, () => {
  void load()
})
</script>

<template>
  <div class="take-shell">
    <div class="take-shell__inner">
      <LoadingState v-if="loading" label="Loading practice session…" />

      <AppAlert v-else-if="loadError" tone="error" title="Could not open session">
        <p>{{ loadError }}</p>
        <AppButton class="retry" variant="secondary" size="sm" :to="{ name: 'dashboard' }">
          Back to Dashboard
        </AppButton>
      </AppAlert>

      <div v-else-if="attempt && pkg && currentQuestion" class="take">
        <header class="take-bar panel">
          <div class="take-bar__left">
            <button
              type="button"
              class="tool-btn back-btn"
              aria-label="Back to package"
              :disabled="submitting || leaving"
              @click="requestLeave"
            >
              <ArrowLeft :size="16" :stroke-width="2" aria-hidden="true" />
              <span>Back</span>
            </button>
            <div class="take-bar__info">
              <p class="take-bar__title">{{ pkg.title }}</p>
              <p class="t-caption t-secondary">
                Question {{ currentIndex + 1 }}/{{ orderedQuestions.length }} ·
                {{ answeredSlots.length }} answered
              </p>
            </div>
          </div>

          <div class="take-bar__right">
            <ExamTimer
              :started-at="attempt.startedAt"
              :ends-at="endsAt"
              :paused-at="pausedAt"
              :total-paused-ms="totalPausedMs"
              :configured-minutes="attempt.config.timerMinutes ?? null"
              :allow-pause="attempt.config.allowPause"
              :active="attempt.status === 'IN_PROGRESS'"
              @toggle-pause="togglePause"
              @expired="onTimerExpired"
            />

            <div class="take-bar__tools">
              <button type="button" class="tool-btn" @click="openDrawer('scratchpad')">
                <NotebookPen :size="16" :stroke-width="1.75" aria-hidden="true" />
                <span>Scratchpad</span>
              </button>
              <button
                v-if="attempt.config.showCalculator"
                type="button"
                class="tool-btn"
                @click="openDrawer('calculator')"
              >
                <Calculator :size="16" :stroke-width="1.75" aria-hidden="true" />
                <span>Calculator</span>
              </button>
              <button
                v-if="attempt.config.openBook && pkg.cheatSheet"
                type="button"
                class="tool-btn"
                @click="openDrawer('cheatsheet')"
              >
                <BookOpen :size="16" :stroke-width="1.75" aria-hidden="true" />
                <span>Formulas</span>
              </button>
              <button
                type="button"
                class="tool-btn tool-btn--nav"
                @click="mobileNavOpen = !mobileNavOpen"
              >
                <LayoutGrid :size="16" :stroke-width="1.75" aria-hidden="true" />
                <span>Questions ({{ currentIndex + 1 }}/{{ orderedQuestions.length }})</span>
              </button>
            </div>
          </div>
        </header>

        <AppAlert
          v-if="showConflictBanner"
          tone="warning"
          title="Session is open in another tab"
        >
          <p>Autosave is paused here to prevent overwriting your progress.</p>
          <div class="conflict-actions">
            <AppButton size="sm" @click="takeOverSession">Take Over</AppButton>
            <AppButton size="sm" variant="secondary" @click="reloadFromServer">
              Reload Latest
            </AppButton>
          </div>
        </AppAlert>

        <section v-if="isPaused" class="panel paused-card">
          <h2 class="t-h3">Session Paused</h2>
          <AppButton :icon="Play" @click="togglePause">Resume</AppButton>
        </section>

        <div v-else class="take-layout">
          <!-- Question info card (left on desktop, top on mobile) -->
          <aside class="panel info-card" aria-label="Active question info">
            <div class="info-card__num">
              <span class="t-caption t-secondary">Question</span>
              <strong class="t-numeric-lg">{{ currentIndex + 1 }}</strong>
              <span class="t-caption t-secondary">of {{ orderedQuestions.length }}</span>
            </div>
            <div class="info-card__meta">
              <AppBadge :tone="statusBadgeInfo.tone" :label="statusBadgeInfo.label" />
              <p v-if="isOptionalEssay(currentQuestion, hasAutoGraded)" class="t-caption t-secondary">
                <strong>Optional · Not scored</strong>
              </p>
              <p v-else-if="currentQuestion.type === 'essay'" class="t-body-sm">
                <strong>{{ currentQuestion.points }} pts</strong>
                <span class="t-caption t-secondary"> · Self-graded</span>
              </p>
              <p v-else class="t-body-sm">
                <strong>{{ currentQuestion.points }} pts</strong>
              </p>
            </div>
            <button
              type="button"
              class="flag-btn"
              :class="{ 'flag-btn--active': flags.includes(currentQuestion.id) }"
              :aria-pressed="flags.includes(currentQuestion.id)"
              @click="toggleFlag(currentQuestion.id)"
            >
              <Flag :size="16" :stroke-width="2" aria-hidden="true" />
              <span>{{ flags.includes(currentQuestion.id) ? 'Flagged' : 'Flag' }}</span>
            </button>
          </aside>

          <!-- Main question body -->
          <section class="panel question-card" aria-label="Question content">
            <header class="question-card__head">
              <div class="question-card__badges">
                <AppBadge tone="info" :label="QUESTION_TYPE_LABEL[currentQuestion.type]" />
                <AppBadge v-if="currentQuestion.topic" tone="outline" :label="currentQuestion.topic" />
                <AppBadge
                  v-if="currentQuestion.difficulty"
                  tone="outline"
                  :label="DIFFICULTY_LABEL[currentQuestion.difficulty]"
                />
              </div>
            </header>

            <div class="question-card__body">
              <div class="question-card__stem">
                <RichContent :content="currentQuestion.stem" />
                <MediaViewer
                  v-for="(item, mIdx) in currentQuestion.media ?? []"
                  :key="mIdx"
                  :media="item"
                />
              </div>

              <div class="question-card__input">
                <MultipleChoiceQuestion
                  v-if="currentQuestion.type === 'multiple_choice'"
                  ref="mcRef"
                  :question="currentQuestion"
                  :answer="asMcAnswer(answers[currentQuestion.id])"
                  :option-order="attempt.optionOrders[currentQuestion.id]"
                  @update="updateAnswer(currentQuestion.id, $event)"
                />
                <TrueFalseQuestion
                  v-else-if="currentQuestion.type === 'true_false'"
                  ref="tfRef"
                  :question="currentQuestion"
                  :answer="asTfAnswer(answers[currentQuestion.id])"
                  :show-validation="showTfValidation"
                  @update="updateAnswer(currentQuestion.id, $event)"
                />
                <EssayQuestion
                  v-else-if="currentQuestion.type === 'essay'"
                  :question="currentQuestion"
                  :answer="asEssayAnswer(answers[currentQuestion.id])"
                  :optional="isOptionalEssay(currentQuestion, hasAutoGraded)"
                  @update="updateAnswer(currentQuestion.id, $event)"
                />
                <FillInGroupQuestion
                  v-else
                  :question="currentQuestion"
                  :answer="asFigAnswer(answers[currentQuestion.id])"
                  @update="updateAnswer(currentQuestion.id, $event)"
                />
              </div>
            </div>

            <footer class="question-card__foot">
              <AppButton
                variant="secondary"
                size="sm"
                :icon="ChevronLeft"
                :disabled="currentIndex === 0"
                @click="goTo(currentIndex - 1)"
              >
                Previous
              </AppButton>

              <span class="save-indicator t-caption">
                <template v-if="saveState === 'saving'">Saving…</template>
                <template v-else-if="saveState === 'saved'">
                  <Check :size="14" :stroke-width="2" aria-hidden="true" /> Saved
                </template>
                <template v-else-if="saveState === 'error'">Saved locally</template>
              </span>

              <AppButton
                v-if="currentIndex < orderedQuestions.length - 1"
                size="sm"
                :right-icon="ChevronRight"
                @click="goTo(currentIndex + 1)"
              >
                Next
              </AppButton>
              <AppButton v-else size="sm" :icon="Send" @click="requestSubmit">
                Submit
              </AppButton>
            </footer>
          </section>

          <!-- Desktop sticky navigator -->
          <div class="desktop-nav">
            <QuestionNavigator
              :slots="navSlots"
              :current-index="currentIndex"
              :disabled="submitting"
              @jump="goTo"
              @submit="requestSubmit"
            />
          </div>
        </div>

        <!-- Mobile / Tablet navigator modal -->
        <AppModal v-model:open="mobileNavOpen" title="Question Navigator">
          <QuestionNavigator
            :slots="navSlots"
            :current-index="currentIndex"
            :disabled="submitting"
            embedded
            @jump="goTo"
            @submit="
              () => {
                mobileNavOpen = false
                requestSubmit()
              }
            "
          />
          <template #footer>
            <AppButton variant="secondary" @click="mobileNavOpen = false">Close</AppButton>
          </template>
        </AppModal>

        <!-- Scratchpad / Calculator / Open-Book Drawer -->
        <TakeToolDrawer
          :open="drawerOpen"
          :active-tab="drawerTab"
          :question-number="currentIndex + 1"
          :scratchpad-text="scratchpad[currentQuestion.id] ?? ''"
          :show-calculator="attempt.config.showCalculator"
          :cheat-sheet="attempt.config.openBook ? pkg.cheatSheet : null"
          @close="drawerOpen = false"
          @update:active-tab="drawerTab = $event"
          @update:scratchpad-text="updateScratchpad"
        />

        <!-- Submit Confirmation Modal -->
        <AppModal
          v-model:open="submitModalOpen"
          title="Submit answers?"
          :busy="submitting"
        >
          <dl class="submit-stats">
            <div>
              <dt>Answered</dt>
              <dd>{{ answeredSlots.length }}</dd>
            </div>
            <div>
              <dt>Remaining (scored)</dt>
              <dd>{{ unansweredRequiredSlots.length + partialSlots.length }}</dd>
            </div>
            <div>
              <dt>Flagged</dt>
              <dd>{{ flaggedSlots.length }}</dd>
            </div>
          </dl>

          <AppAlert
            v-if="unansweredRequiredSlots.length > 0 || partialSlots.length > 0 || flaggedSlots.length > 0"
            tone="warning"
            title="Incomplete attempt"
          >
            <p>
              {{ unansweredRequiredSlots.length }} unanswered · {{ partialSlots.length }} partial ·
              {{ flaggedSlots.length }} flagged
              <span v-if="optionalEssayCount > 0">
                · {{ optionalEssayCount }} optional essay{{ optionalEssayCount === 1 ? '' : 's' }} excluded from total score
              </span>
            </p>
          </AppAlert>

          <AppAlert
            v-if="hasSelfGradeItems"
            tone="info"
            title="Self-grade after submitting"
          >
            <p v-if="scoredEssayCount > 0">
              This set includes <strong>{{ scoredEssayCount }} scored essay{{ scoredEssayCount === 1 ? '' : 's' }}</strong> that count toward your total score once self-graded against the official rubric on the Results page.
            </p>
            <p v-else>
              True/False points count your <strong>True/False choice only</strong> (not your reason), and essays are <strong>optional</strong> (excluded from your total score). Review and self-grade both on the Results page.
            </p>
          </AppAlert>

          <template #footer>
            <AppButton variant="secondary" :disabled="submitting" @click="submitModalOpen = false">
              Cancel
            </AppButton>
            <AppButton
              :icon="Send"
              :loading="submitting"
              loading-text="Submitting…"
              @click="finalizeSubmit(false)"
            >
              Submit
            </AppButton>
          </template>
        </AppModal>

        <!-- Leave / Save & Continue Later Confirmation Modal -->
        <AppModal
          v-model:open="leaveModalOpen"
          title="Leave practice session?"
          description="Your progress is kept safe so you can pick up right where you left off later."
          :busy="leaving"
        >
          <dl class="submit-stats">
            <div>
              <dt>Answered</dt>
              <dd>{{ answeredSlots.length }}/{{ orderedQuestions.length }}</dd>
            </div>
            <div>
              <dt>Remaining</dt>
              <dd>{{ orderedQuestions.length - answeredSlots.length }}</dd>
            </div>
            <div>
              <dt>Flagged</dt>
              <dd>{{ flaggedSlots.length }}</dd>
            </div>
          </dl>

          <AppAlert
            v-if="attempt.config.allowPause"
            tone="info"
            title="Saved &amp; timer paused automatically"
          >
            <p>
              All answers, flags, and scratchpad notes will be saved and your timer will pause while
              you're away. Resume anytime from the package page or Dashboard.
            </p>
          </AppAlert>
          <AppAlert
            v-else
            tone="warning"
            title="Saved · Timer continues running"
          >
            <p>
              All answers, flags, and scratchpad notes will be saved so you can resume later, but
              pause is disabled for this session so the timer will keep counting down.
            </p>
          </AppAlert>

          <template #footer>
            <AppButton variant="secondary" :disabled="leaving" @click="cancelLeave">
              Continue Practice
            </AppButton>
            <AppButton
              :icon="LogOut"
              :loading="leaving"
              loading-text="Saving…"
              @click="confirmLeave"
            >
              Save &amp; Leave
            </AppButton>
          </template>
        </AppModal>

        <!-- Time-Up Auto-Submit Modal -->
        <AppModal
          v-model:open="timeUpModalOpen"
          title="Time's up"
          :busy="true"
        >
          <LoadingState label="Submitting automatically…" />
        </AppModal>
      </div>
    </div>
  </div>
</template>

<style scoped>
.take-shell {
  min-height: 100dvh;
  background: var(--bg-page);
  padding: var(--space-4) var(--space-6) var(--space-10);
  overflow-x: clip;
}
.take-shell__inner {
  max-width: 1380px;
  width: 100%;
  margin: 0 auto;
}
.take {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  min-width: 0;
  max-width: 100%;
}
.take-bar {
  position: sticky;
  top: var(--space-3);
  z-index: 15;
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
}
.take-bar__left {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-width: 0;
  flex: 1 1 240px;
}
.take-bar__info {
  display: flex;
  flex-direction: column;
  min-width: 0;
  flex: 1 1 auto;
}
.back-btn {
  flex: none;
}
.take-bar__title {
  font-size: 15px;
  line-height: 22px;
  font-weight: 700;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.take-bar__right {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.take-bar__tools {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.tool-btn {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 40px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}
.tool-btn:hover {
  background: var(--bg-page);
  border-color: var(--border-strong);
}
.tool-btn--nav {
  display: none;
}
.conflict-actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin-top: var(--space-3);
}
.paused-card {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-12) var(--space-6);
  text-align: center;
}
.take-layout {
  display: grid;
  grid-template-columns: 156px minmax(0, 1fr) 224px;
  gap: var(--space-4);
  align-items: start;
}
.info-card {
  position: sticky;
  top: 84px;
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-4);
}
.info-card__num {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.info-card__meta {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: var(--space-2);
}
.flag-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  width: 100%;
  min-height: 38px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}
.flag-btn:hover {
  border-color: var(--brand-merah);
  color: var(--brand-merah);
}
.flag-btn--active {
  background: var(--brand-merah-subtle);
  border-color: var(--brand-merah);
  color: var(--brand-merah);
}
.question-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
  padding: var(--space-6);
  min-width: 0;
  max-width: 100%;
}
.question-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2);
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--divider);
}
.question-card__badges {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.question-card__body {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
  min-width: 0;
  max-width: 100%;
}
.question-card__stem {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  min-width: 0;
  max-width: 100%;
}
.question-card__input {
  min-width: 0;
  max-width: 100%;
}
.question-card__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding-top: var(--space-4);
  border-top: 1px solid var(--divider);
}
.save-indicator {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  color: var(--text-secondary);
}
.desktop-nav {
  position: sticky;
  top: 84px;
}
.submit-stats {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-3);
  margin: 0;
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  text-align: center;
}
.submit-stats > div {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
}
.submit-stats dt {
  font-size: 12px;
  color: var(--text-secondary);
}
.submit-stats dd {
  margin: 2px 0 0;
  font-size: 22px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
}
.jump-chips {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin-top: var(--space-2);
}
.retry {
  margin-top: var(--space-3);
}

@media (max-width: 1240px) {
  .take-layout {
    grid-template-columns: 172px minmax(0, 1fr);
  }
  .desktop-nav {
    display: none;
  }
  .tool-btn--nav {
    display: inline-flex;
  }
}

@media (max-width: 860px) {
  .take-layout {
    grid-template-columns: minmax(0, 1fr);
  }
  .info-card {
    position: static;
    flex-direction: row;
    align-items: center;
    justify-content: space-between;
    flex-wrap: wrap;
    padding: var(--space-3) var(--space-4);
  }
  .info-card__num {
    flex-direction: row;
    align-items: baseline;
    gap: var(--space-2);
  }
  .info-card__num .t-numeric-lg {
    font-size: 20px;
    line-height: 26px;
  }
  .info-card__meta {
    flex-direction: row;
    align-items: center;
  }
  .flag-btn {
    width: auto;
  }
}

@media (max-width: 640px) {
  .take-shell {
    padding: var(--space-2) var(--space-3) var(--space-8);
  }
  .take-bar {
    position: sticky;
    top: var(--space-2);
    gap: var(--space-2);
    padding: var(--space-2) var(--space-3);
  }
  .take-bar__left {
    display: none;
  }
  .take-bar__right {
    width: 100%;
    justify-content: space-between;
  }
  .take-bar__tools {
    width: 100%;
    justify-content: flex-start;
  }
  .tool-btn {
    min-height: 36px;
    padding: 0 var(--space-2);
    font-size: 12px;
  }
  .question-card {
    padding: var(--space-4);
  }
  .save-indicator {
    order: 3;
    width: 100%;
    justify-content: center;
  }
}
</style>
