<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  ArrowRight,
  CalendarClock,
  ChevronRight,
  Clock,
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
const draftDates = ref<ExamDateItem[]>([])
const newExam = reactive({
  course: '',
  section: '',
  label: '',
  date: '',
})

const COURSE_OPTIONS = computed(() =>
  coursesStore.activeCourses.map((c) => ({ value: c.code, label: c.code })),
)
const selectedExamCourse = computed(
  () => coursesStore.findCourse(newExam.course) ?? coursesStore.activeCourses[0],
)
const SECTION_OPTIONS = computed(() =>
  (selectedExamCourse.value?.sections ?? []).map((s) => ({ value: s.id, label: s.label })),
)

watch(
  () => newExam.course,
  () => {
    const secs = selectedExamCourse.value?.sections ?? []
    if (secs.length && !secs.some((s) => s.id === newExam.section)) {
      newExam.section = secs[0]!.id
    }
  },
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
    error.value = parseApiError(e, 'Ringkasan dashboard gagal dimuat.').message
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

function countdownMeta(isoDate: string) {
  const diff = daysUntil(isoDate)
  if (diff < 0) return { label: `Lewat ${Math.abs(diff)} hari`, tone: 'neutral' as const }
  if (diff === 0) return { label: 'Hari ini!', tone: 'error' as const }
  if (diff <= 3) return { label: `H-${diff}`, tone: 'error' as const }
  if (diff <= 7) return { label: `H-${diff}`, tone: 'warning' as const }
  return { label: `H-${diff}`, tone: 'info' as const }
}

const examCountdowns = computed(() =>
  (dashboard.value?.examDates ?? []).map((item) => ({
    ...item,
    meta: countdownMeta(item.date),
  })),
)

const courseRows = computed(() =>
  coursesStore.activeCourses.map((course) => ({
    course,
    sections: course.sections.map((section) => {
      const list = packages.value.filter((p) => p.course === course.code && p.section === section.id)
      const done = list.filter((p) => p.attemptCount > 0).length
      const scored = list.filter((p) => p.bestScorePercent !== null)
      const avgBest =
        scored.length > 0
          ? scored.reduce((s, p) => s + (p.bestScorePercent ?? 0), 0) / scored.length
          : null
      return {
        section,
        primary: `${list.length} paket`,
        secondary: list.length
          ? `${done}/${list.length} dikerjakan${avgBest !== null ? ` · terbaik rata-rata ${persen(avgBest)}` : ''}`
          : 'Belum ada paket',
        pct: list.length ? Math.round((done / list.length) * 100) : 0,
      }
    }),
  })),
)

function openExamModal() {
  draftDates.value = (dashboard.value?.examDates ?? []).map((d) => ({ ...d }))
  const firstCourse = coursesStore.activeCourses[0] ?? coursesStore.allCourses[0]
  newExam.course = firstCourse?.code ?? ''
  newExam.section = firstCourse?.sections[0]?.id ?? 'latihan-scele'
  newExam.label = ''
  newExam.date = ''
  examModalOpen.value = true
}

function addDraftExam() {
  if (!newExam.date || !newExam.course) return
  const label =
    newExam.label.trim() || `${coursesStore.sectionLabel(newExam.course, newExam.section)} ${newExam.course}`
  draftDates.value = [
    ...draftDates.value,
    {
      id: `exam-${Date.now().toString(36)}`,
      course: newExam.course,
      section: newExam.section || 'latihan-scele',
      label,
      date: newExam.date,
    },
  ].sort((a, b) => a.date.localeCompare(b.date))
  newExam.label = ''
  newExam.date = ''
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
    toast.success('Jadwal hitung mundur ujian disimpan.')
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal menyimpan tanggal ujian.').message)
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
    toast.success('Sesi yang berjalan berhasil direset.')
    await load()
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal mereset sesi.').message)
  } finally {
    resettingContinue.value = false
  }
}
</script>

<template>
  <PageHeader title="Dashboard">
    <template #actions>
      <AppButton variant="secondary" :icon="CalendarClock" @click="openExamModal">
        Tanggal Ujian
      </AppButton>
    </template>
  </PageHeader>

  <LoadingState v-if="loading" label="Memuat dashboard…" />
  <AppAlert v-else-if="error" tone="error" title="Dashboard belum bisa ditampilkan">
    <p>{{ error }}</p>
    <AppButton class="retry" variant="secondary" size="sm" @click="load">Coba lagi</AppButton>
  </AppAlert>

  <template v-else-if="dashboard">
    <!-- Continue Last Session Banner -->
    <section
      v-if="dashboard.continueItem"
      class="panel continue-card continue-card--active"
      aria-label="Lanjutkan terakhir"
    >
      <div class="continue-card__info">
        <div class="continue-card__tags">
          <AppBadge tone="warning" label="Sedang dikerjakan" />
          <AppBadge
            tone="info"
            :label="`${dashboard.continueItem.course} · ${coursesStore.sectionLabel(dashboard.continueItem.course, dashboard.continueItem.section)}`"
          />
        </div>
        <h2 class="t-h4">{{ dashboard.continueItem.packageTitle }}</h2>
        <p class="t-body-sm t-secondary">
          {{ dashboard.continueItem.answeredCount }} dari {{ dashboard.continueItem.totalQuestions }} soal
          terisi · terakhir disimpan {{ tanggalJam(dashboard.continueItem.updatedAt) }}
        </p>
      </div>
      <div class="continue-card__actions">
        <AppButton variant="secondary" :icon="Trash2" @click="resetContinueModalOpen = true">
          Reset Sesi
        </AppButton>
        <AppButton
          :icon="RotateCcw"
          :to="{ name: 'take', params: { attemptId: dashboard.continueItem.attemptId } }"
        >
          Lanjutkan Terakhir
        </AppButton>
      </div>
    </section>

    <section
      v-else-if="latestCompleted"
      class="panel continue-card"
      aria-label="Latihan terakhir selesai"
    >
      <div class="continue-card__info">
        <div class="continue-card__tags">
          <AppBadge tone="success" label="Terakhir diselesaikan" />
          <AppBadge tone="info" :label="`${latestCompleted.course} · ${latestCompleted.section.toUpperCase()}`" />
          <AppBadge
            v-if="latestCompleted.pendingSelfGradeCount > 0"
            tone="warning"
            :label="`${latestCompleted.pendingSelfGradeCount} perlu self-grade`"
          />
        </div>
        <h2 class="t-h4">{{ latestCompleted.packageTitle }}</h2>
        <p class="t-body-sm t-secondary">
          Skor <strong>{{ angka(latestCompleted.scoreEarned) }}/{{ angka(latestCompleted.scoreMax) }}</strong>
          ({{ persen(latestCompleted.scorePercent) }}) · durasi {{ durasi(latestCompleted.elapsedSeconds) }} ·
          {{ tanggalJam(latestCompleted.submittedAt) }}
        </p>
      </div>
      <AppButton
        variant="secondary"
        :right-icon="ArrowRight"
        :to="{ name: 'result', params: { attemptId: latestCompleted.attemptId } }"
      >
        Buka Review Hasil
      </AppButton>
    </section>

    <!-- Summary Stats -->
    <section class="cards" aria-label="Ringkasan">
      <StatCard
        label="Paket latihan"
        :value="String(dashboard.summary.totalPackages)"
        :caption="`${dashboard.summary.totalQuestions} soal`"
      />
      <StatCard
        label="Attempt selesai"
        :value="String(dashboard.summary.completedAttempts)"
        :caption="
          dashboard.summary.inProgressAttempts > 0
            ? `${dashboard.summary.inProgressAttempts} berjalan`
            : 'semua tuntas'
        "
      />
      <StatCard
        label="Rata-rata skor"
        :value="persen(dashboard.summary.averageScorePercent)"
        :caption="dashboard.summary.completedAttempts > 0 ? 'skor rata-rata' : '—'"
      />
    </section>

    <!-- Countdown + Weak Topics 2-column row -->
    <div class="insight-grid">
      <section class="panel insight-card" aria-labelledby="countdown-title">
        <header class="insight-card__head">
          <h2 id="countdown-title" class="t-h4">
            <Clock :size="18" :stroke-width="1.75" aria-hidden="true" />
            Hitung Mundur
          </h2>
          <AppButton size="sm" variant="tertiary" :icon="Plus" @click="openExamModal">Atur</AppButton>
        </header>

        <div v-if="examCountdowns.length === 0" class="empty-inline">
          <p class="t-body-sm t-secondary">Belum ada jadwal ujian.</p>
          <AppButton size="sm" variant="secondary" :icon="CalendarClock" @click="openExamModal">
            Tambah Jadwal
          </AppButton>
        </div>

        <ul v-else class="countdown-list">
          <li v-for="item in examCountdowns" :key="item.id" class="countdown-item">
            <div class="countdown-item__main">
              <div class="countdown-item__top">
                <AppBadge tone="outline" :label="`${item.course} · ${item.section.toUpperCase()}`" />
                <strong>{{ item.label }}</strong>
              </div>
              <span class="t-caption t-secondary">{{ tanggal(`${item.date}T00:00:00`) }}</span>
            </div>
            <AppBadge :tone="item.meta.tone" :label="item.meta.label" />
          </li>
        </ul>
      </section>

      <section class="panel insight-card" aria-labelledby="weak-title">
        <header class="insight-card__head">
          <h2 id="weak-title" class="t-h4">
            <TrendingDown :size="18" :stroke-width="1.75" aria-hidden="true" />
            Topik Lemah
          </h2>
        </header>

        <div v-if="dashboard.weakTopics.length === 0" class="empty-inline">
          <p class="t-body-sm t-secondary">Belum ada data topik.</p>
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
                Latih
              </RouterLink>
            </div>
          </li>
        </ul>
      </section>
    </div>

    <!-- Course Progress -->
    <section class="section" aria-labelledby="matkul-title">
      <h2 id="matkul-title" class="t-h4">Progres per mata kuliah</h2>
      <div class="courses">
        <article v-for="row in courseRows" :key="row.course.slug" class="panel course">
          <header>
            <p class="course__code">{{ row.course.code }}</p>
            <p class="course__name">{{ row.course.name }}</p>
          </header>
          <ul class="course__sections">
            <li v-for="item in row.sections" :key="item.section.id">
              <RouterLink
                class="course__link"
                :to="{ name: 'section', params: { course: row.course.slug, section: item.section.id } }"
              >
                <span class="course__label">{{ item.section.label }}</span>
                <span class="course__value">
                  <strong>{{ item.primary }}</strong>
                  <span>{{ item.secondary }}</span>
                </span>
                <ChevronRight :size="18" :stroke-width="1.75" aria-hidden="true" />
              </RouterLink>
            </li>
          </ul>
        </article>
      </div>
    </section>

    <!-- Recent Scores per Package -->
    <section class="section" aria-labelledby="skor-title">
      <h2 id="skor-title" class="t-h4">Skor terakhir</h2>
      <div class="panel scores">
        <p v-if="dashboard.recentScores.length === 0" class="t-body-sm t-secondary">
          Belum ada riwayat.
        </p>
        <ul v-else>
          <li v-for="row in dashboard.recentScores" :key="row.packageId" class="score-row">
            <div class="score-row__main">
              <div class="score-row__head">
                <AppBadge tone="outline" :label="`${row.course} ${row.section.toUpperCase()}`" />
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
                {{ row.attemptCount }}× dikerjakan · terakhir {{ tanggalJam(row.lastSubmittedAt) }}
              </span>
            </div>
            <div class="score-row__right">
              <div class="score-nums">
                <span>Terakhir: <strong>{{ persen(row.lastScorePercent) }}</strong></span>
                <span class="t-secondary">Terbaik: <strong>{{ persen(row.bestScorePercent) }}</strong></span>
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
      title="Reset sesi ini?"
      description="Seluruh jawaban sementara di sesi yang belum dikumpulkan akan dihapus sehingga kamu bisa mulai dari awal."
      :busy="resettingContinue"
    >
      <template #footer>
        <AppButton variant="secondary" :disabled="resettingContinue" @click="resetContinueModalOpen = false">
          Batal
        </AppButton>
        <AppButton
          variant="destructive"
          :loading="resettingContinue"
          loading-text="Mereset…"
          @click="confirmResetContinue"
        >
          Reset Sesi
        </AppButton>
      </template>
    </AppModal>

    <!-- Exam Countdown Editor Modal -->
    <AppModal
      v-model:open="examModalOpen"
      title="Tanggal Ujian"
      :busy="savingDates"
    >
      <div class="exam-form">
        <div class="exam-form__row">
          <SelectField v-model="newExam.course" label="Mata kuliah" :options="COURSE_OPTIONS" />
          <SelectField v-model="newExam.section" label="Jenis" :options="SECTION_OPTIONS" />
        </div>
        <div class="exam-form__row">
          <TextField
            v-model="newExam.label"
            label="Label (opsional)"
            placeholder="cth. UAS KASDAD Sesi Pagi"
          />
          <TextField v-model="newExam.date" label="Tanggal" type="date" required />
        </div>
        <AppButton
          size="sm"
          variant="secondary"
          :icon="Plus"
          :disabled="!newExam.date"
          @click="addDraftExam"
        >
          Tambahkan ke daftar
        </AppButton>
      </div>

      <ul v-if="draftDates.length" class="draft-list">
        <li v-for="d in draftDates" :key="d.id" class="draft-item">
          <div>
            <strong>{{ d.label }}</strong>
            <p class="t-caption t-secondary">
              {{ d.course }} · {{ d.section.toUpperCase() }} · {{ tanggal(`${d.date}T00:00:00`) }}
            </p>
          </div>
          <button
            type="button"
            class="del-btn"
            :aria-label="`Hapus ${d.label}`"
            @click="removeDraftExam(d.id)"
          >
            <Trash2 :size="16" :stroke-width="1.75" />
          </button>
        </li>
      </ul>
      <p v-else class="t-body-sm t-secondary">Daftar jadwal masih kosong.</p>

      <template #footer>
        <AppButton variant="secondary" :disabled="savingDates" @click="examModalOpen = false">
          Batal
        </AppButton>
        <AppButton :loading="savingDates" loading-text="Menyimpan…" @click="saveExamDates">
          Simpan Jadwal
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
.countdown-list,
.weak-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  margin: 0;
  padding: 0;
  list-style: none;
}
.countdown-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-3);
  border: 1px solid var(--divider);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.countdown-item__main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.countdown-item__top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
  font-size: 14px;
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
  grid-template-columns: repeat(auto-fill, minmax(300px, 1fr));
  gap: var(--space-4);
}
.course {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-5);
}
.course__code {
  font-size: 18px;
  line-height: 26px;
  font-weight: 700;
}
.course__name {
  font-size: 13px;
  line-height: 18px;
  color: var(--text-secondary);
}
.course__sections {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin: 0;
  padding: 0;
  list-style: none;
}
.course__link {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-height: 52px;
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  color: var(--text-primary);
  text-decoration: none;
}
.course__link:hover {
  border-color: var(--action-primary);
  background: var(--action-primary-subtle);
  color: var(--text-primary);
}
.course__label {
  flex: none;
  width: 112px;
  font-weight: 600;
}
.course__value {
  display: flex;
  flex-direction: column;
  flex: 1 1 auto;
  min-width: 0;
  font-size: 13px;
  line-height: 18px;
  color: var(--text-secondary);
}
.course__value strong {
  font-size: 14px;
  color: var(--text-primary);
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
  .insight-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
@media (max-width: 640px) {
  .continue-card,
  .insight-card,
  .scores {
    padding: var(--space-4);
  }
  .cards {
    grid-template-columns: repeat(2, minmax(0, 1fr));
    gap: var(--space-3);
  }
  .courses,
  .exam-form__row {
    grid-template-columns: minmax(0, 1fr);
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
