<script setup lang="ts">
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ArrowLeft, Check, Flag, Printer, X } from 'lucide-vue-next'
import { studyHubApi } from '@/api/studyHub'
import type { Attempt, QuestionScore } from '@/schemas/attempt.schema'
import type { PackageDetail } from '@/schemas/package.schema'
import {
  DIFFICULTY_LABEL,
  QUESTION_TYPE_LABEL,
  type Blank,
  type FillInGroup,
  type MultipleChoice,
  type Question,
} from '@/schemas/question.schema'
import {
  asEssayAnswer,
  asFigAnswer,
  asMcAnswer,
  asTfAnswer,
  formatExpectedBlankAnswer,
  formatUserBlankAnswer,
  gradeAttempt,
  gradeBlank,
  isOptionalEssay,
} from '@/domain/grading'
import { parseFillInTemplate } from '@/domain/templateParser'
import { useCoursesStore } from '@/stores/courses'
import { parseApiError } from '@/utils/apiError'
import { angka, durasi, persen, tanggal, tanggalJam } from '@/utils/format'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppButton from '@/components/ui/AppButton.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import LogoMark from '@/components/ui/LogoMark.vue'
import RichContent from '@/components/content/RichContent.vue'
import MediaViewer from '@/components/content/MediaViewer.vue'

type PrintMode = 'blank' | 'key' | 'result'

const route = useRoute()
const coursesStore = useCoursesStore()
const router = useRouter()

const loading = ref(true)
const error = ref('')
const pkg = ref<PackageDetail | null>(null)
const attempt = ref<Attempt | null>(null)

const mode = ref<PrintMode>('blank')
const includeScratchpad = ref(true)
const includeCheatSheet = ref(true)

const sheetRef = ref<HTMLElement | null>(null)
const readyMediaCount = ref(0)
const printing = ref(false)
let autoPrintFired = false
let autoPrintTimer: ReturnType<typeof setTimeout> | null = null

function clearAutoPrintTimer() {
  if (autoPrintTimer !== null) {
    clearTimeout(autoPrintTimer)
    autoPrintTimer = null
  }
}

onBeforeUnmount(clearAutoPrintTimer)

const isAttemptRoute = computed(() => route.name === 'print-attempt')

const orderedQuestions = computed<Question[]>(() => {
  if (!pkg.value) return []
  if (attempt.value?.questionOrder?.length) {
    const byId = new Map(pkg.value.questions.map((q) => [q.id, q]))
    const list = attempt.value.questionOrder
      .map((id) => byId.get(id))
      .filter((q): q is Question => !!q)
    if (list.length) return list
  }
  return pkg.value.questions
})

const totalMediaCount = computed(() => {
  let count = 0
  for (const q of orderedQuestions.value) {
    count += q.media?.length ?? 0
    if (q.type === 'multiple_choice') {
      for (const o of q.options) {
        if (o.media) count++
      }
    }
  }
  return count
})

const mediaReady = computed(() => totalMediaCount.value === 0 || readyMediaCount.value >= totalMediaCount.value)

const graded = computed(() => {
  if (!attempt.value) return null
  return gradeAttempt(orderedQuestions.value, attempt.value.answers ?? {}, attempt.value.selfGrades ?? {})
})

const scoreById = computed(() => {
  const map = new Map<string, QuestionScore>()
  for (const qs of graded.value?.breakdown.perQuestion ?? []) {
    map.set(qs.questionId, qs)
  }
  return map
})

const hasAutoGraded = computed(() => orderedQuestions.value.some((q) => q.type !== 'essay'))
const optionalEssayCount = computed(() =>
  orderedQuestions.value.filter((q) => isOptionalEssay(q, hasAutoGraded.value)).length,
)
const totalPoints = computed(() =>
  orderedQuestions.value.reduce((s, q) => {
    if (isOptionalEssay(q, hasAutoGraded.value)) return s
    return s + q.points
  }, 0),
)
const resultPct = computed(() => {
  if (!graded.value || !graded.value.scoreMax) return 0
  return (graded.value.scoreEarned / graded.value.scoreMax) * 100
})

const modeLabel = computed(() => {
  if (mode.value === 'blank') return 'Mode 1 · Blank Worksheet'
  if (mode.value === 'key') return 'Mode 2 · Questions, Answer Key & Explanations'
  return 'Mode 3 · Attempt Result Report'
})

const backRoute = computed(() => {
  if (attempt.value) return { name: 'result', params: { attemptId: attempt.value.id } }
  if (pkg.value) {
    const course = coursesStore.findCourse(pkg.value.course)
    if (course) {
      return {
        name: 'section-detail',
        params: { course: course.slug, section: pkg.value.section, packageId: pkg.value.id },
      }
    }
  }
  return { name: 'dashboard' }
})

const printedDate = computed(() => tanggal(new Date().toISOString()))

async function waitForAllImagesDecoded(timeoutMs = 12000) {
  await nextTick()
  const root = sheetRef.value
  if (!root) return

  const deadline = Date.now() + timeoutMs
  while (!mediaReady.value && Date.now() < deadline) {
    await new Promise((r) => setTimeout(r, 100))
  }
  await nextTick()

  const imgs = Array.from(root.querySelectorAll('img'))
  await Promise.all(
    imgs.map(async (img) => {
      if (!img.complete) {
        await new Promise<void>((resolve) => {
          const timer = setTimeout(resolve, Math.max(500, deadline - Date.now()))
          const done = () => {
            clearTimeout(timer)
            resolve()
          }
          img.addEventListener('load', done, { once: true })
          img.addEventListener('error', done, { once: true })
        })
      }
      if (img.naturalWidth > 0 && typeof img.decode === 'function') {
        await img.decode().catch(() => undefined)
      }
    }),
  )

  if ('fonts' in document && document.fonts?.ready) {
    await document.fonts.ready.catch(() => undefined)
  }
  await new Promise<void>((resolve) =>
    requestAnimationFrame(() => requestAnimationFrame(() => resolve())),
  )
}

async function load() {
  clearAutoPrintTimer()
  loading.value = true
  error.value = ''
  readyMediaCount.value = 0
  autoPrintFired = false

  let loadedOk = false
  try {
    if (isAttemptRoute.value) {
      const attId = String(route.params.attemptId)
      const att = await studyHubApi.getAttempt(attId)
      const p = await studyHubApi.getPackage(att.packageId)
      attempt.value = att
      pkg.value = p
      mode.value = (route.query.mode as PrintMode) || 'result'
      includeScratchpad.value = route.query.scratchpad === '1'
      document.title = `Results PDF — ${p.title} · Study Hub`
    } else {
      const pkgId = String(route.params.packageId)
      const p = await studyHubApi.getPackage(pkgId)
      attempt.value = null
      pkg.value = p
      mode.value = route.query.mode === 'key' ? 'key' : 'blank'
      includeScratchpad.value = route.query.scratchpad !== '0'
      document.title = `${mode.value === 'key' ? 'Answer Key' : 'Worksheet'} PDF — ${p.title} · Study Hub`
    }
    loadedOk = true
  } catch (e) {
    error.value = parseApiError(e, 'Failed to load printable document.').message
  } finally {
    loading.value = false
  }

  if (!loadedOk) return
  await nextTick()

  if (route.query.autoprint === '1') {
    if (totalMediaCount.value === 0 || mediaReady.value) {
      void triggerAutoPrint()
    } else {
      // Generous fallback so slow/large images finish downloading before print dialog opens
      autoPrintTimer = setTimeout(() => {
        void triggerAutoPrint()
      }, 15000)
    }
  }
}

async function triggerAutoPrint() {
  if (autoPrintFired) return
  autoPrintFired = true
  clearAutoPrintTimer()
  await waitForAllImagesDecoded(8000)
  window.print()
}

function onMediaReady() {
  readyMediaCount.value++
  if (route.query.autoprint === '1' && mediaReady.value && !autoPrintFired) {
    clearAutoPrintTimer()
    autoPrintTimer = setTimeout(() => {
      void triggerAutoPrint()
    }, 150)
  }
}

async function triggerPrint() {
  if (printing.value) return
  printing.value = true
  try {
    await waitForAllImagesDecoded(12000)
    window.print()
  } finally {
    printing.value = false
  }
}

function goBack() {
  if (window.history.length > 1) router.back()
  else void router.push(backRoute.value)
}

function isLongQuestion(q: Question): boolean {
  if (q.type === 'fill_in_group' && q.blanks.length > 6) return true
  if (q.stem.length > 520) return true
  if ((mode.value === 'key' || mode.value === 'result') && (q.workedSteps?.length ?? 0) > 3) return true
  return false
}

function orderedMcOptions(q: MultipleChoice) {
  const order = attempt.value?.optionOrders?.[q.id]
  if (!order?.length) return q.options
  const byId = new Map(q.options.map((o) => [o.id, o]))
  const list = order.map((id) => byId.get(id)).filter((o): o is NonNullable<typeof o> => !!o)
  return list.length === q.options.length ? list : q.options
}

function findBlank(q: FillInGroup, blankId: string): Blank | undefined {
  return q.blanks.find((b) => b.id === blankId)
}

function resultStatusLabel(status: QuestionScore['status'] | undefined): string {
  switch (status) {
    case 'correct':
      return 'Correct'
    case 'partial':
      return 'Partial'
    case 'pending':
      return 'Needs self-grade'
    case 'unanswered':
      return 'Unanswered'
    default:
      return 'Incorrect'
  }
}

onMounted(load)
watch(() => [route.params.packageId, route.params.attemptId], load)
</script>

<template>
  <div class="print-page">
    <!-- Non-printing screen toolbar -->
    <header class="print-toolbar no-print">
      <div class="print-toolbar__inner">
        <div class="print-toolbar__left">
          <AppButton size="sm" variant="secondary" :icon="ArrowLeft" @click="goBack">
            Back
          </AppButton>

          <div class="mode-switch" role="group" aria-label="Select print mode">
            <button
              type="button"
              class="ms-btn"
              :class="{ 'ms-btn--active': mode === 'blank' }"
              @click="mode = 'blank'"
            >
              Mode 1: Blank Worksheet
            </button>
            <button
              type="button"
              class="ms-btn"
              :class="{ 'ms-btn--active': mode === 'key' }"
              @click="mode = 'key'"
            >
              Mode 2: Key &amp; Explanations
            </button>
            <button
              v-if="attempt"
              type="button"
              class="ms-btn"
              :class="{ 'ms-btn--active': mode === 'result' }"
              @click="mode = 'result'"
            >
              Mode 3: Attempt Results
            </button>
          </div>
        </div>

        <div class="print-toolbar__right">
          <label v-if="mode === 'blank'" class="tb-check">
            <input v-model="includeScratchpad" type="checkbox" class="selection-checkbox" />
            <span>Scratchpad space</span>
          </label>
          <label v-if="pkg?.cheatSheet && mode !== 'result'" class="tb-check">
            <input v-model="includeCheatSheet" type="checkbox" class="selection-checkbox" />
            <span>Formula sheet</span>
          </label>
          <span class="tb-ready" :class="{ 'tb-ready--pending': !mediaReady }">
            {{ mediaReady ? 'Ready to print (A4)' : `Loading media (${readyMediaCount}/${totalMediaCount})…` }}
          </span>
          <AppButton
            size="sm"
            :icon="Printer"
            :loading="printing || !mediaReady"
            :loading-text="!mediaReady ? 'Loading media…' : 'Preparing PDF…'"
            @click="triggerPrint"
          >
            Print / Save PDF
          </AppButton>
        </div>
      </div>
    </header>

    <div v-if="loading" class="print-state">
      <LoadingState label="Preparing A4 printable document…" />
    </div>

    <div v-else-if="error" class="print-state">
      <AppAlert tone="error" title="Could not load printable document">
        <p>{{ error }}</p>
        <AppButton size="sm" variant="secondary" :to="backRoute">Back</AppButton>
      </AppAlert>
    </div>

    <!-- A4 Printable Sheet -->
    <article v-else-if="pkg" ref="sheetRef" class="print-sheet">
      <header class="print-doc-header">
        <div class="doc-top">
          <div class="doc-brand">
            <LogoMark compact />
            <div class="doc-course">
              <span class="doc-pill">{{ pkg.course }} · {{ pkg.section.toUpperCase() }}</span>
              <span class="doc-mode">{{ modeLabel }}</span>
            </div>
          </div>
          <dl class="doc-meta">
            <div>
              <dt>Print date</dt>
              <dd>{{ printedDate }}</dd>
            </div>
            <div>
              <dt>Questions</dt>
              <dd>{{ orderedQuestions.length }} questions</dd>
            </div>
            <div>
              <dt>Total points</dt>
              <dd>
                {{ angka(totalPoints) }} pts<template v-if="optionalEssayCount > 0"> (+{{ optionalEssayCount }} optional essay{{ optionalEssayCount > 1 ? 's' : '' }})</template>
              </dd>
            </div>
            <div>
              <dt>Suggested time</dt>
              <dd>{{ pkg.suggestedMinutes }} min</dd>
            </div>
          </dl>
        </div>

        <h1 class="doc-title">{{ pkg.title }}</h1>
        <p v-if="pkg.description" class="doc-desc">{{ pkg.description }}</p>

        <!-- Mode 1 Student Identity Strip -->
        <div v-if="mode === 'blank'" class="doc-student-strip">
          <span>Name / Notes: <span class="write-line write-line--lg" /></span>
          <span>Start / End: <span class="write-line write-line--sm" /></span>
        </div>

        <!-- Mode 3 Attempt Score Summary Strip -->
        <div v-if="mode === 'result' && attempt && graded" class="doc-result-strip">
          <div>
            <span>Total Score</span>
            <strong>{{ angka(graded.scoreEarned) }} / {{ angka(graded.scoreMax) }}</strong>
          </div>
          <div>
            <span>Percentage</span>
            <strong>{{ persen(resultPct) }}</strong>
          </div>
          <div>
            <span>Duration</span>
            <strong>{{ durasi(attempt.elapsedSeconds) }}</strong>
          </div>
          <div>
            <span>Submitted</span>
            <strong>{{ tanggalJam(attempt.submittedAt ?? attempt.updatedAt) }}</strong>
          </div>
        </div>
      </header>

      <!-- Optional Cheat Sheet Appendix -->
      <section
        v-if="pkg.cheatSheet && includeCheatSheet && mode !== 'result'"
        class="doc-cheatsheet"
        aria-label="Formula Sheet"
      >
        <p class="doc-cheatsheet__title">Formula Reference / Cheat Sheet (Open Book)</p>
        <RichContent :content="pkg.cheatSheet" />
      </section>

      <!-- Questions -->
      <section class="doc-questions" aria-label="Question List">
        <div
          v-for="(q, idx) in orderedQuestions"
          :key="q.id"
          class="print-question"
          :class="{ 'print-question--long': isLongQuestion(q) }"
        >
          <header class="print-question__head">
            <div class="pq-left">
              <span class="pq-num">Question {{ idx + 1 }}</span>
              <span class="pq-tag">{{ QUESTION_TYPE_LABEL[q.type] }}</span>
              <span v-if="q.topic" class="pq-tag pq-tag--muted">{{ q.topic }}</span>
              <span v-if="q.difficulty" class="pq-tag pq-tag--muted">
                {{ DIFFICULTY_LABEL[q.difficulty] }}
              </span>
              <span
                v-if="mode === 'result' && attempt?.flags.includes(q.id)"
                class="pq-tag pq-tag--flag"
              >
                <Flag :size="11" :stroke-width="2" /> Flagged
              </span>
            </div>

            <div class="pq-right">
              <strong v-if="isOptionalEssay(q, hasAutoGraded)" class="pq-pts">Optional · Self-grade</strong>
              <strong v-else-if="q.type === 'essay'" class="pq-pts">{{ angka(q.points) }} pts · Self-grade</strong>
              <template v-else-if="mode === 'result' && scoreById.get(q.id)">
                <span class="pq-status" :class="`pq-status--${scoreById.get(q.id)!.status}`">
                  {{ resultStatusLabel(scoreById.get(q.id)!.status) }}
                </span>
                <strong class="pq-pts">
                  {{ angka(scoreById.get(q.id)!.earned) }} / {{ angka(q.points) }} pts
                </strong>
              </template>
              <strong v-else class="pq-pts">{{ angka(q.points) }} pts</strong>
            </div>
          </header>

          <div class="pq-stem">
            <RichContent :content="q.stem" />
            <div v-for="(media, mIdx) in q.media ?? []" :key="mIdx" class="print-media-block">
              <MediaViewer :media="media" printable @ready="onMediaReady" />
            </div>
          </div>

          <!-- MULTIPLE CHOICE -->
          <div v-if="q.type === 'multiple_choice'" class="pq-body">
            <p v-if="q.correctOptionIds.length > 1" class="pq-hint">
              Select all correct answers ({{ q.correctOptionIds.length }} answers).
            </p>
            <ul class="pq-mc-list">
              <li
                v-for="(opt, oIdx) in orderedMcOptions(q)"
                :key="opt.id"
                class="pq-mc-item"
                :class="{
                  'pq-mc-item--key':
                    (mode === 'key' && q.correctOptionIds.includes(opt.id)) ||
                    (mode === 'result' &&
                      attempt &&
                      q.correctOptionIds.includes(opt.id) &&
                      asMcAnswer(attempt.answers[q.id]).optionIds.includes(opt.id)),
                  'pq-mc-item--miss':
                    mode === 'result' &&
                    attempt &&
                    !q.correctOptionIds.includes(opt.id) &&
                    asMcAnswer(attempt.answers[q.id]).optionIds.includes(opt.id),
                  'pq-mc-item--missed-key':
                    mode === 'result' &&
                    attempt &&
                    q.correctOptionIds.includes(opt.id) &&
                    !asMcAnswer(attempt.answers[q.id]).optionIds.includes(opt.id),
                }"
              >
                <span class="pq-mc-mark" aria-hidden="true">
                  <template v-if="mode === 'blank'">
                    {{ q.correctOptionIds.length > 1 ? '☐' : '○' }}
                  </template>
                  <template v-else-if="mode === 'key'">
                    <Check v-if="q.correctOptionIds.includes(opt.id)" :size="14" :stroke-width="2.5" />
                    <span v-else>{{ q.correctOptionIds.length > 1 ? '☐' : '○' }}</span>
                  </template>
                  <template v-else-if="attempt">
                    <Check
                      v-if="q.correctOptionIds.includes(opt.id)"
                      :size="14"
                      :stroke-width="2.5"
                    />
                    <X
                      v-else-if="asMcAnswer(attempt.answers[q.id]).optionIds.includes(opt.id)"
                      :size="14"
                      :stroke-width="2.5"
                    />
                    <span v-else>·</span>
                  </template>
                </span>
                <span class="pq-mc-letter">{{ String.fromCharCode(65 + oIdx) }}.</span>
                <div class="pq-mc-text">
                  <RichContent :content="opt.text" inline />
                  <div v-if="opt.media" class="print-media-block">
                    <MediaViewer :media="opt.media" printable @ready="onMediaReady" />
                  </div>
                </div>
                <span
                  v-if="mode === 'key' && q.correctOptionIds.includes(opt.id)"
                  class="pq-badge pq-badge--ok"
                >
                  Key
                </span>
                <template v-else-if="mode === 'result' && attempt">
                  <span
                    v-if="
                      asMcAnswer(attempt.answers[q.id]).optionIds.includes(opt.id) &&
                      q.correctOptionIds.includes(opt.id)
                    "
                    class="pq-badge pq-badge--ok"
                  >
                    Your choice · Correct
                  </span>
                  <span
                    v-else-if="asMcAnswer(attempt.answers[q.id]).optionIds.includes(opt.id)"
                    class="pq-badge pq-badge--bad"
                  >
                    Your choice · Incorrect
                  </span>
                  <span
                    v-else-if="q.correctOptionIds.includes(opt.id)"
                    class="pq-badge pq-badge--key"
                  >
                    Key
                  </span>
                </template>
              </li>
            </ul>
          </div>

          <!-- TRUE / FALSE -->
          <div v-else-if="q.type === 'true_false'" class="pq-body">
            <template v-if="mode === 'blank'">
              <div class="pq-tf-blank">
                <span>☐ <strong>True</strong></span>
                <span>☐ <strong>False</strong></span>
              </div>
              <div class="pq-tf-lines">
                <p class="pq-tf-lines__label">Reason (optional — self-graded after practice):</p>
                <div class="ruled-line" />
                <div class="ruled-line" />
                <div class="ruled-line" />
              </div>
            </template>

            <template v-else-if="mode === 'key'">
              <p class="pq-tf-key">
                Answer key:
                <strong class="pq-badge pq-badge--ok">{{ q.correctAnswer ? 'True' : 'False' }}</strong>
              </p>
              <div class="pq-ref-box">
                <p class="pq-ref-box__label">Reference reason</p>
                <RichContent :content="q.referenceReason" />
              </div>
            </template>

            <template v-else-if="attempt">
              <div class="pq-tf-res-row">
                <span>
                  Your answer:
                  <strong>
                    {{
                      asTfAnswer(attempt.answers[q.id]).value === null
                        ? 'Unanswered'
                        : asTfAnswer(attempt.answers[q.id]).value
                          ? 'True'
                          : 'False'
                    }}
                  </strong>
                </span>
                <span>
                  Key: <strong>{{ q.correctAnswer ? 'True' : 'False' }}</strong>
                </span>
                <span
                  v-if="q.correctAnswer === false || asTfAnswer(attempt.answers[q.id]).reason.trim()"
                  class="pq-badge"
                  :class="
                    attempt.selfGrades[q.id] === true
                      ? 'pq-badge--ok'
                      : attempt.selfGrades[q.id] === false
                        ? 'pq-badge--bad'
                        : 'pq-badge--warn'
                  "
                >
                  Reason self-grade:
                  {{
                    attempt.selfGrades[q.id] === true
                      ? 'Matches'
                      : attempt.selfGrades[q.id] === false
                        ? 'Needs review'
                        : 'Not self-graded'
                  }}
                </span>
              </div>
              <div class="print-tf-compare">
                <div class="pq-ref-box">
                  <p class="pq-ref-box__label">Your reason</p>
                  <p v-if="asTfAnswer(attempt.answers[q.id]).reason.trim()">
                    {{ asTfAnswer(attempt.answers[q.id]).reason }}
                  </p>
                  <p v-else class="t-muted">—</p>
                </div>
                <div class="pq-ref-box pq-ref-box--tinted">
                  <p class="pq-ref-box__label">Reference reason</p>
                  <RichContent :content="q.referenceReason" />
                </div>
              </div>
            </template>
          </div>

          <!-- ESSAY -->
          <div v-else-if="q.type === 'essay'" class="pq-body">
            <template v-if="mode === 'blank'">
              <div class="pq-tf-lines">
                <p class="pq-tf-lines__label">Answer:</p>
                <div class="ruled-line" />
                <div class="ruled-line" />
                <div class="ruled-line" />
                <div class="ruled-line" />
                <div class="ruled-line" />
              </div>
            </template>

            <template v-else-if="mode === 'key'">
              <div class="pq-ref-box pq-ref-box--tinted">
                <p class="pq-ref-box__label">Reference Answer / Rubric</p>
                <RichContent :content="q.referenceAnswer" />
                <ul v-if="q.rubricPoints?.length" class="print-steps">
                  <li v-for="(rp, rIdx) in q.rubricPoints" :key="rIdx">
                    <RichContent :content="rp" inline />
                  </li>
                </ul>
              </div>
            </template>

            <template v-else-if="attempt">
              <div class="print-tf-compare">
                <div class="pq-ref-box">
                  <p class="pq-ref-box__label">Your response</p>
                  <p v-if="asEssayAnswer(attempt.answers[q.id]).text.trim()" class="pq-essay-text">
                    {{ asEssayAnswer(attempt.answers[q.id]).text }}
                  </p>
                  <p v-else class="t-muted">—</p>
                </div>
                <div class="pq-ref-box pq-ref-box--tinted">
                  <p class="pq-ref-box__label">Reference Answer / Rubric</p>
                  <RichContent :content="q.referenceAnswer" />
                </div>
              </div>
            </template>
          </div>

          <!-- FILL-IN-GROUP -->
          <div v-else class="pq-body pq-fig">
            <template v-for="(line, lIdx) in parseFillInTemplate(q.template)" :key="lIdx">
              <div v-if="line.kind === 'spacer'" class="pq-fig__spacer" />
              <h4 v-else-if="line.kind === 'heading'" class="pq-fig__heading">
                <template v-for="(seg, si) in line.segments" :key="si">
                  <RichContent v-if="seg.kind === 'text'" :content="seg.text" inline />
                </template>
              </h4>
              <table v-else-if="line.kind === 'table'" class="pq-table">
                <thead v-if="line.headers.length">
                  <tr>
                    <th v-for="(cell, ci) in line.headers" :key="ci">
                      <template v-for="(seg, si) in cell" :key="si">
                        <RichContent v-if="seg.kind === 'text'" :content="seg.text" inline />
                      </template>
                    </th>
                  </tr>
                </thead>
                <tbody>
                  <tr v-for="(row, ri) in line.rows" :key="ri">
                    <td v-for="(cell, ci) in row" :key="ci">
                      <template v-for="(seg, si) in cell" :key="si">
                        <RichContent v-if="seg.kind === 'text'" :content="seg.text" inline />
                        <template v-else-if="findBlank(q, seg.blankId)">
                          <span v-if="mode === 'blank'" class="pq-blank-slot">
                            <span class="pq-blank-box" />
                          </span>
                          <span v-else-if="mode === 'key'" class="pq-key-pill">
                            <RichContent :content="formatExpectedBlankAnswer(findBlank(q, seg.blankId)!)" inline />
                          </span>
                          <span
                            v-else-if="attempt"
                            class="pq-res-pill"
                            :class="
                              gradeBlank(
                                findBlank(q, seg.blankId)!,
                                asFigAnswer(attempt.answers[q.id]).blanks[seg.blankId],
                              ).correct
                                ? 'pq-res-pill--ok'
                                : 'pq-res-pill--bad'
                            "
                          >
                            {{
                              formatUserBlankAnswer(
                                findBlank(q, seg.blankId)!,
                                asFigAnswer(attempt.answers[q.id]).blanks[seg.blankId],
                              )
                            }}
                            <strong
                              v-if="
                                !gradeBlank(
                                  findBlank(q, seg.blankId)!,
                                  asFigAnswer(attempt.answers[q.id]).blanks[seg.blankId],
                                ).correct
                              "
                              class="pq-res-key"
                            >
                              → {{ formatExpectedBlankAnswer(findBlank(q, seg.blankId)!) }}
                            </strong>
                          </span>
                        </template>
                      </template>
                    </td>
                  </tr>
                </tbody>
              </table>
              <div v-else :class="line.kind === 'bullet' ? 'pq-fig__bullet' : 'pq-fig__para'">
                <span v-if="line.kind === 'bullet'" class="pq-fig__dot">{{ line.marker }}</span>
                <div class="pq-fig__flow">
                  <template v-for="(seg, si) in line.segments" :key="si">
                    <RichContent v-if="seg.kind === 'text'" :content="seg.text" inline />
                    <template v-else-if="findBlank(q, seg.blankId)">
                      <!-- Mode 1: Blank handwriting slot -->
                      <template v-if="mode === 'blank'">
                        <span
                          v-if="
                            findBlank(q, seg.blankId)!.inputType === 'radio' ||
                            findBlank(q, seg.blankId)!.inputType === 'select' ||
                            findBlank(q, seg.blankId)!.inputType === 'checkbox'
                          "
                          class="pq-choice-inline"
                        >
                          (
                          <span
                            v-for="opt in findBlank(q, seg.blankId)!.options ?? []"
                            :key="opt.id"
                            class="pq-choice-opt"
                          >
                            ☐ <RichContent :content="opt.label" inline />
                          </span>
                          )
                        </span>
                        <span v-else class="pq-blank-slot">
                          <span
                            class="pq-blank-box"
                            :class="
                              findBlank(q, seg.blankId)!.inputType === 'text'
                                ? 'pq-blank-box--wide'
                                : ''
                            "
                          />
                          <span v-if="findBlank(q, seg.blankId)!.unit" class="pq-blank-unit">
                            {{ findBlank(q, seg.blankId)!.unit }}
                          </span>
                        </span>
                      </template>

                      <!-- Mode 2: Key pill -->
                      <span v-else-if="mode === 'key'" class="pq-key-pill">
                        <RichContent :content="formatExpectedBlankAnswer(findBlank(q, seg.blankId)!)" inline />
                      </span>

                      <!-- Mode 3: User answer + status + key -->
                      <span
                        v-else-if="attempt"
                        class="pq-res-pill"
                        :class="
                          gradeBlank(
                            findBlank(q, seg.blankId)!,
                            asFigAnswer(attempt.answers[q.id]).blanks[seg.blankId],
                          ).correct
                            ? 'pq-res-pill--ok'
                            : 'pq-res-pill--bad'
                        "
                      >
                        {{
                          gradeBlank(
                            findBlank(q, seg.blankId)!,
                            asFigAnswer(attempt.answers[q.id]).blanks[seg.blankId],
                          ).correct
                            ? '✓'
                            : '✗'
                        }}
                        <RichContent
                          :content="
                            formatUserBlankAnswer(
                              findBlank(q, seg.blankId)!,
                              asFigAnswer(attempt.answers[q.id]).blanks[seg.blankId],
                            )
                          "
                          inline
                        />
                        <strong
                          v-if="
                            !gradeBlank(
                              findBlank(q, seg.blankId)!,
                              asFigAnswer(attempt.answers[q.id]).blanks[seg.blankId],
                            ).correct
                          "
                          class="pq-res-key"
                        >
                          → <RichContent :content="formatExpectedBlankAnswer(findBlank(q, seg.blankId)!)" inline />
                        </strong>
                      </span>
                    </template>
                  </template>
                </div>
              </div>
            </template>
          </div>

          <!-- Mode 1: Optional Scratchpad Box -->
          <div v-if="mode === 'blank' && includeScratchpad" class="print-scratchbox">
            <span>Scratchpad — Question {{ idx + 1 }}</span>
          </div>

          <!-- Mode 2 & 3: Explanation & Worked Steps -->
          <div
            v-if="
              (mode === 'key' || mode === 'result') &&
              (q.explanation || (q.workedSteps && q.workedSteps.length))
            "
            class="print-explain"
          >
            <div v-if="q.explanation" class="print-explain__sec">
              <p class="print-explain__label">Explanation</p>
              <RichContent :content="q.explanation" />
            </div>
            <div v-if="q.workedSteps && q.workedSteps.length" class="print-explain__sec">
              <p class="print-explain__label">Worked Steps</p>
              <ol class="print-steps">
                <li v-for="(step, sIdx) in q.workedSteps" :key="sIdx">
                  <RichContent :content="step" inline />
                </li>
              </ol>
            </div>
          </div>

          <!-- Mode 3: User scratchpad notes if any -->
          <div
            v-if="mode === 'result' && attempt?.scratchpad?.[q.id]?.trim()"
            class="print-user-note"
          >
            <p class="print-explain__label">Your scratchpad notes</p>
            <pre>{{ attempt.scratchpad[q.id] }}</pre>
          </div>
        </div>
      </section>
    </article>
  </div>
</template>

<style scoped>
.print-page {
  min-height: 100dvh;
  background: #eef1f6;
  padding-bottom: var(--space-12);
}
.print-toolbar {
  position: sticky;
  top: 0;
  z-index: 30;
  background: var(--bg-surface);
  border-bottom: 1px solid var(--border-default);
  box-shadow: var(--shadow-1);
}
.print-toolbar__inner {
  max-width: 1120px;
  margin: 0 auto;
  padding: var(--space-3) var(--space-4);
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
}
.print-toolbar__left,
.print-toolbar__right {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.mode-switch {
  display: inline-flex;
  flex-wrap: wrap;
  gap: 4px;
  padding: 3px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.ms-btn {
  min-height: 32px;
  padding: 0 var(--space-3);
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}
.ms-btn--active {
  background: var(--action-primary);
  color: var(--text-on-primary);
}
.tb-check {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
  cursor: pointer;
}
.tb-ready {
  font-size: 12px;
  font-weight: 600;
  color: var(--success);
  padding: 2px 8px;
  border-radius: var(--radius-full);
  background: var(--success-subtle);
}
.tb-ready--pending {
  color: var(--warning);
  background: var(--warning-subtle);
}
.print-state {
  max-width: 720px;
  margin: var(--space-8) auto;
  padding: 0 var(--space-4);
}
.print-sheet {
  max-width: 210mm;
  margin: var(--space-6) auto 0;
  padding: 16mm 15mm;
  background: #ffffff;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-2);
  color: #1a1f2b;
  font-size: 10.5pt;
  line-height: 1.55;
}
.print-doc-header {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding-bottom: 14px;
  margin-bottom: 16px;
  border-bottom: 2px solid #255087;
}
.doc-top {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 12px;
}
.doc-brand {
  display: flex;
  align-items: center;
  gap: 12px;
}
.doc-course {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.doc-pill {
  display: inline-block;
  width: fit-content;
  padding: 2px 8px;
  border-radius: 4px;
  background: #e9eff7;
  color: #255087;
  font-size: 9pt;
  font-weight: 700;
  letter-spacing: 0.4px;
}
.doc-mode {
  font-size: 9pt;
  font-weight: 600;
  color: #4e5667;
}
.doc-meta {
  display: grid;
  grid-template-columns: repeat(2, auto);
  gap: 4px 16px;
  margin: 0;
  font-size: 9pt;
}
.doc-meta dt {
  color: #6b7385;
  display: inline;
  margin-right: 4px;
}
.doc-meta dd {
  display: inline;
  margin: 0;
  font-weight: 700;
}
.doc-title {
  font-size: 16pt;
  line-height: 1.25;
  font-weight: 700;
  color: #1a1f2b;
}
.doc-desc {
  font-size: 9.5pt;
  color: #4e5667;
}
.doc-student-strip {
  display: flex;
  flex-wrap: wrap;
  gap: 12px 24px;
  padding-top: 6px;
  font-size: 9.5pt;
}
.write-line {
  display: inline-block;
  border-bottom: 1px solid #6b7385;
  vertical-align: baseline;
}
.write-line--lg {
  width: 210px;
}
.write-line--sm {
  width: 110px;
}
.doc-result-strip {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 8px;
  padding: 10px 12px;
  border-radius: 6px;
  background: #f5f7fa;
  border: 1px solid #d6dce6;
}
.doc-result-strip > div {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.doc-result-strip span {
  font-size: 8.5pt;
  color: #4e5667;
}
.doc-result-strip strong {
  font-size: 11pt;
  color: #1a1f2b;
  font-variant-numeric: tabular-nums;
}
.doc-cheatsheet {
  margin-bottom: 18px;
  padding: 10px 14px;
  border: 1px solid #c9d5e6;
  border-radius: 6px;
  background: #f7f9fc;
  font-size: 9.5pt;
}
.doc-cheatsheet__title {
  font-size: 9.5pt;
  font-weight: 700;
  color: #255087;
  margin-bottom: 6px;
}
.doc-questions {
  display: flex;
  flex-direction: column;
  gap: 18px;
}
.print-question {
  display: flex;
  flex-direction: column;
  gap: 10px;
  padding-bottom: 16px;
  border-bottom: 1px solid #dce1ea;
}
.print-question:last-child {
  border-bottom: 0;
  padding-bottom: 0;
}
.print-question__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: 8px;
}
.pq-left,
.pq-right {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 6px;
}
.pq-num {
  font-size: 11.5pt;
  font-weight: 700;
  color: #255087;
}
.pq-tag {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 1px 7px;
  border-radius: 4px;
  background: #eef3f9;
  color: #255087;
  font-size: 8.5pt;
  font-weight: 600;
}
.pq-tag--muted {
  background: #f3f4f6;
  color: #4e5667;
}
.pq-tag--flag {
  background: #fdecec;
  color: #c62828;
}
.pq-pts {
  font-size: 9.5pt;
  font-variant-numeric: tabular-nums;
}
.pq-status {
  padding: 1px 8px;
  border-radius: 999px;
  font-size: 8.5pt;
  font-weight: 700;
}
.pq-status--correct {
  background: #e7f6ec;
  color: #157347;
}
.pq-status--partial,
.pq-status--pending {
  background: #fef3e1;
  color: #b25e09;
}
.pq-status--wrong {
  background: #fdecec;
  color: #b42318;
}
.pq-status--unanswered {
  background: #f1f3f5;
  color: #4e5667;
}
.pq-stem :deep(.rich) {
  font-size: 10.5pt;
  line-height: 1.55;
}
.pq-hint {
  font-size: 9pt;
  font-weight: 600;
  color: #0d6683;
  margin-bottom: 6px;
}
.pq-mc-list {
  display: flex;
  flex-direction: column;
  gap: 6px;
  margin: 0;
  padding: 0;
  list-style: none;
}
.pq-mc-item {
  display: flex;
  align-items: flex-start;
  gap: 8px;
  padding: 6px 10px;
  border: 1px solid #e1e5ed;
  border-radius: 5px;
}
.pq-mc-item--key {
  background: #eef9f1;
  border-color: #157347;
}
.pq-mc-item--miss {
  background: #fef2f2;
  border-color: #c62828;
}
.pq-mc-item--missed-key {
  background: #f7fafc;
  border: 1px dashed #157347;
}
.pq-mc-mark {
  flex: none;
  width: 18px;
  font-size: 11pt;
  line-height: 1.4;
  text-align: center;
  color: #255087;
}
.pq-mc-letter {
  flex: none;
  font-weight: 700;
}
.pq-mc-text {
  flex: 1 1 auto;
  min-width: 0;
}
.pq-mc-text :deep(.rich) {
  font-size: 10pt;
}
.pq-badge {
  flex: none;
  padding: 1px 7px;
  border-radius: 999px;
  font-size: 8pt;
  font-weight: 700;
  white-space: nowrap;
}
.pq-badge--ok {
  background: #e7f6ec;
  color: #157347;
  border: 1px solid #157347;
}
.pq-badge--bad {
  background: #fdecec;
  color: #b42318;
  border: 1px solid #b42318;
}
.pq-badge--key {
  background: #ffffff;
  color: #157347;
  border: 1px solid #157347;
}
.pq-badge--warn {
  background: #fef3e1;
  color: #b25e09;
  border: 1px solid #b25e09;
}
.pq-tf-blank {
  display: flex;
  gap: 28px;
  font-size: 10.5pt;
  margin-bottom: 8px;
}
.pq-tf-lines__label {
  font-size: 9pt;
  color: #4e5667;
  margin-bottom: 4px;
}
.ruled-line {
  height: 22px;
  border-bottom: 1px dotted #9aa3b2;
}
.pq-tf-key {
  display: flex;
  align-items: center;
  gap: 8px;
  margin-bottom: 8px;
  font-size: 10pt;
}
.pq-tf-res-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 10px 18px;
  margin-bottom: 8px;
  font-size: 9.5pt;
}
.print-tf-compare {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 10px;
}
.pq-ref-box {
  padding: 8px 10px;
  border: 1px solid #d6dce6;
  border-radius: 5px;
  font-size: 9.5pt;
}
.pq-ref-box--tinted {
  background: #f5f7fa;
}
.pq-ref-box__label {
  font-size: 8pt;
  font-weight: 700;
  text-transform: uppercase;
  color: #4e5667;
  margin-bottom: 4px;
}
.pq-ref-box :deep(.rich) {
  font-size: 9.5pt;
  line-height: 1.45;
}
.t-muted {
  color: #6b7385;
}
.pq-fig {
  display: flex;
  flex-direction: column;
  gap: 5px;
}
.pq-fig__spacer {
  height: 6px;
}
.pq-fig__heading {
  font-size: 10pt;
  font-weight: 700;
  color: #255087;
  margin: 6px 0 2px;
}
.pq-fig__bullet {
  display: flex;
  align-items: flex-start;
  gap: 6px;
  padding-left: 6px;
}
.pq-fig__dot {
  flex: none;
  color: #6b7385;
  line-height: 1.9;
}
.pq-fig__flow {
  flex: 1 1 auto;
  min-width: 0;
  line-height: 1.9;
}
.pq-fig__flow :deep(.rich) {
  font-size: 10pt;
}
.pq-blank-slot {
  display: inline-flex;
  align-items: baseline;
  gap: 4px;
  margin: 0 3px;
}
.pq-blank-box {
  display: inline-block;
  width: 72px;
  height: 18px;
  border-bottom: 1.5px solid #255087;
  background: #f8fafc;
  vertical-align: bottom;
}
.pq-blank-box--wide {
  width: 132px;
}
.pq-blank-unit {
  font-size: 9pt;
  color: #4e5667;
}
.pq-choice-inline {
  display: inline;
  font-size: 9.5pt;
  color: #1a1f2b;
  margin: 0 3px;
}
.pq-choice-opt {
  display: inline-block;
  margin: 0 5px;
  white-space: nowrap;
}
.pq-key-pill {
  display: inline-block;
  padding: 0 7px;
  margin: 0 2px;
  border: 1px solid #157347;
  border-radius: 4px;
  background: #e7f6ec;
  color: #157347;
  font-weight: 700;
  font-size: 9.5pt;
}
.pq-res-pill {
  display: inline-block;
  padding: 0 7px;
  margin: 0 2px;
  border-radius: 4px;
  font-size: 9pt;
  font-weight: 600;
}
.pq-res-pill--ok {
  background: #e7f6ec;
  border: 1px solid #157347;
  color: #157347;
}
.pq-res-pill--bad {
  background: #fdecec;
  border: 1px solid #b42318;
  color: #b42318;
}
.pq-res-key {
  color: #1a1f2b;
  margin-left: 3px;
}
.print-scratchbox {
  margin-top: 6px;
  min-height: 76px;
  padding: 6px 10px;
  border: 1px dashed #9aa3b2;
  border-radius: 6px;
  color: #7c8596;
  font-size: 8.5pt;
}
.print-explain {
  display: flex;
  flex-direction: column;
  gap: 8px;
  padding: 10px 12px;
  border-radius: 6px;
  background: #f5f7fa;
  border: 1px solid #dce1ea;
  font-size: 9.5pt;
}
.print-explain :deep(.rich) {
  font-size: 9.5pt;
  line-height: 1.5;
}
.print-explain__label {
  font-size: 8.5pt;
  font-weight: 700;
  text-transform: uppercase;
  color: #255087;
  margin-bottom: 3px;
}
.print-steps {
  margin: 0;
  padding-left: 18px;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.print-user-note {
  padding: 8px 10px;
  border: 1px dashed #9aa3b2;
  border-radius: 5px;
}
.print-user-note pre {
  margin: 0;
  white-space: pre-wrap;
  font-family: ui-monospace, 'Cascadia Code', Consolas, monospace;
  font-size: 8.5pt;
}
.pq-essay-text {
  white-space: pre-wrap;
}
.pq-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 9pt;
  margin: 6px 0;
}
.pq-table th,
.pq-table td {
  padding: 4px 6px;
  border: 1px solid #cbd3e0;
  text-align: center;
}
.pq-table th {
  background: #f5f7fa;
  font-weight: 700;
}

@media (max-width: 720px) {
  .print-sheet {
    margin: var(--space-3);
    padding: var(--space-4);
  }
  .doc-result-strip,
  .print-tf-compare {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 520px) {
  .doc-result-strip,
  .print-tf-compare {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
