<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import {
  ArrowRight,
  Award,
  BarChart3,
  CheckCircle2,
  HelpCircle,
  ShieldAlert,
  Trophy,
} from 'lucide-vue-next'
import { studyHubApi } from '@/api/studyHub'
import type { Attempt } from '@/schemas/attempt.schema'
import type { PackageSummary } from '@/schemas/package.schema'
import { CEFR_BANDS, evaluateEnglishPerformance } from '@/domain/toeflScoring'
import { parseApiError } from '@/utils/apiError'
import { persen, tanggalJam } from '@/utils/format'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppModal from '@/components/ui/AppModal.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import StatCard from '@/components/ui/StatCard.vue'

const loading = ref(true)
const error = ref('')
const packages = ref<PackageSummary[]>([])
const attempts = ref<Attempt[]>([])
const howItWorksOpen = ref(false)

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [pkgList, attList] = await Promise.all([
      studyHubApi.listPackages('ENGLISH'),
      studyHubApi.listAttempts(),
    ])
    packages.value = pkgList
    attempts.value = attList
  } catch (e) {
    error.value = parseApiError(e, 'Failed to load English performance summary.').message
  } finally {
    loading.value = false
  }
}

onMounted(load)

const report = computed(() => evaluateEnglishPerformance(packages.value, attempts.value))
const cefrTable = [CEFR_BANDS.C2, CEFR_BANDS.C1, CEFR_BANDS.B2, CEFR_BANDS.B1, CEFR_BANDS.A2]

function barClass(idx: number | null): string {
  if (idx === null) return 'bar--empty'
  if (idx >= 75) return 'bar--high'
  if (idx >= 60) return 'bar--mid'
  return 'bar--low'
}
</script>

<template>
  <PageHeader
    title="ENGLISH — Performance"
    subtitle="CEFR proficiency estimates, section breakdown, and projected TOEFL ITP score (excluding Listening)."
  >
    <template #actions>
      <AppButton variant="secondary" :icon="HelpCircle" @click="howItWorksOpen = true">
        See how it works
      </AppButton>
    </template>
  </PageHeader>

  <LoadingState v-if="loading" label="Calculating proficiency…" />
  <AppAlert v-else-if="error" tone="error" title="Unable to load performance">
    <p>{{ error }}</p>
    <AppButton class="retry" variant="secondary" size="sm" @click="load">Retry</AppButton>
  </AppAlert>

  <template v-else>
    <!-- Overall Level + Projected TOEFL Hero -->
    <section class="hero-grid" aria-label="Overall proficiency">
      <article class="panel hero-card hero-card--cefr">
        <div class="hero-card__label">
          <Award :size="18" :stroke-width="1.75" aria-hidden="true" />
          <span>Overall Level (CEFR)</span>
        </div>
        <div v-if="report.overallCefr" class="hero-card__main">
          <strong class="hero-card__grade">{{ report.overallCefr.code }}</strong>
          <div>
            <p class="hero-card__title">{{ report.overallCefr.title }}</p>
            <p class="t-body-sm t-secondary">
              Weighted Proficiency Index: <strong>{{ report.overallIndex }}/100</strong> ·
              {{ report.evaluatedSectionCount }}/6 sections evaluated
            </p>
          </div>
        </div>
        <div v-else class="hero-card__empty">
          <strong class="hero-card__grade hero-card__grade--muted">—</strong>
          <p class="t-body-sm t-secondary">
            Complete at least <strong>1 full pack (100% answered)</strong> to unlock your CEFR level estimate.
          </p>
        </div>
      </article>

      <article class="panel hero-card hero-card--toefl">
        <div class="hero-card__label">
          <Trophy :size="18" :stroke-width="1.75" aria-hidden="true" />
          <span>Projected TOEFL ITP (No Listening)</span>
        </div>
        <div v-if="report.projectedToefl !== null" class="hero-card__main">
          <strong class="hero-card__grade">{{ report.projectedToefl }}</strong>
          <div>
            <p class="hero-card__title">ETS Scale 310–677</p>
            <p class="t-body-sm t-secondary">
              <template v-if="report.projectedToeflSource === 'tryout'">
                Based on full TOEFL Tryouts · Best: <strong>{{ report.bestTryoutToefl }}</strong>
              </template>
              <template v-else>
                Preliminary projection from Structure &amp; Written Expression + Reading
              </template>
            </p>
          </div>
        </div>
        <div v-else class="hero-card__empty">
          <strong class="hero-card__grade hero-card__grade--muted">—</strong>
          <p class="t-body-sm t-secondary">
            Finish a full <strong>90-question TOEFL Tryout</strong> — or complete both a Structure &amp; Written Expression pack and a Reading pack.
          </p>
        </div>
      </article>
    </section>

    <!-- Eligibility Audit Stats -->
    <section class="stats-grid" aria-label="Evaluation summary">
      <StatCard
        label="Eligible attempts"
        :value="String(report.totalEligibleAttempts)"
        caption="100% answered & fully graded"
      />
      <StatCard
        label="Excluded (incomplete)"
        :value="String(report.totalExcludedIncomplete)"
        caption="unanswered items or partial retry"
      />
      <StatCard
        label="Pending essay review"
        :value="String(report.totalExcludedPending)"
        caption="awaiting self-grade"
      />
    </section>

    <!-- Per-Subsidebar Breakdown -->
    <section class="block" aria-labelledby="per-sec-heading">
      <h2 id="per-sec-heading" class="t-h4 block__title">
        <BarChart3 :size="18" :stroke-width="1.75" aria-hidden="true" />
        Section Breakdown
      </h2>

      <div class="sec-grid">
        <article v-for="sec in report.sections" :key="sec.sectionId" class="panel sec-card">
          <header class="sec-card__head">
            <div>
              <h3 class="sec-card__title">{{ sec.label }}</h3>
              <p class="t-caption t-secondary">{{ sec.confidenceLabel }}</p>
            </div>
            <AppBadge v-if="sec.cefr" :tone="sec.cefr.tone" :label="sec.cefr.shortLabel" />
            <AppBadge v-else tone="neutral" label="Not rated" />
          </header>

          <div class="sec-card__metrics">
            <div class="metric">
              <span class="t-caption t-secondary">Weighted Index</span>
              <strong>{{ sec.weightedIndex !== null ? `${sec.weightedIndex}/100` : '—' }}</strong>
            </div>
            <div class="metric">
              <span class="t-caption t-secondary">Raw Accuracy</span>
              <strong>{{ persen(sec.rawAccuracy) }}</strong>
            </div>
            <div class="metric">
              <span class="t-caption t-secondary">Full Packs</span>
              <strong>{{ sec.distinctCompletedPackages }}/{{ sec.totalPackages }}</strong>
            </div>
          </div>

          <div class="bar-track" aria-hidden="true">
            <div
              class="bar-fill"
              :class="barClass(sec.weightedIndex)"
              :style="{ width: `${Math.min(100, sec.weightedIndex ?? 0)}%` }"
            />
          </div>

          <p v-if="sec.sectionId === 'tryout' && sec.bestTryoutToefl !== null" class="t-caption tryout-note">
            <Trophy :size="13" aria-hidden="true" />
            Latest TOEFL ITP: <strong>{{ sec.latestTryoutToefl }}</strong> · Best:
            <strong>{{ sec.bestTryoutToefl }}</strong>
          </p>

          <p v-if="sec.excludedIncompleteCount > 0 || sec.excludedPendingCount > 0" class="t-caption excluded-note">
            <ShieldAlert :size="13" aria-hidden="true" />
            <template v-if="sec.excludedIncompleteCount > 0">
              {{ sec.excludedIncompleteCount }} attempt(s) excluded due to unanswered items or partial retry.
            </template>
            <template v-if="sec.excludedPendingCount > 0">
              {{ sec.excludedPendingCount }} attempt(s) awaiting essay self-grading.
            </template>
          </p>

          <div v-if="sec.recentEligible.length > 0" class="recent-mini">
            <div v-for="att in sec.recentEligible.slice(0, 2)" :key="att.attemptId" class="recent-mini__row">
              <RouterLink
                class="recent-mini__link"
                :to="{ name: 'result', params: { attemptId: att.attemptId } }"
              >
                {{ att.packageTitle }}
              </RouterLink>
              <span class="t-caption t-secondary">
                <template v-if="att.tryoutToefl">
                  TOEFL <strong>{{ att.tryoutToefl.projectedTotal }}</strong> ·
                </template>
                {{ att.correctCount }}/{{ att.totalQuestions }} correct · {{ tanggalJam(att.submittedAt) }}
              </span>
            </div>
          </div>

          <footer class="sec-card__foot">
            <AppButton
              size="sm"
              variant="secondary"
              :right-icon="ArrowRight"
              :to="{ name: 'section', params: { course: 'english', section: sec.sectionId } }"
            >
              Practice {{ sec.label }}
            </AppButton>
          </footer>
        </article>
      </div>
    </section>

    <!-- How It Works Modal -->
    <AppModal
      v-model:open="howItWorksOpen"
      size="lg"
      title="How CEFR & TOEFL ITP Scoring Works"
      description="Transparent breakdown of how your proficiency levels and projected TOEFL scores are computed."
    >
      <div class="method-modal">
        <div class="method-grid">
          <div class="method-item">
            <h3>
              <CheckCircle2 :size="15" aria-hidden="true" />
              1. Strict 100% Completion Rule
            </h3>
            <p class="t-body-sm t-secondary">
              Proficiency is measured by accuracy quality, not question volume. Only <strong>fully completed packs (0 blank answers)</strong> count. Any submission with even 1 skipped question, a partial "Retry Missed" run, or an ungraded essay is automatically excluded.
            </p>
          </div>

          <div class="method-item">
            <h3>
              <CheckCircle2 :size="15" aria-hidden="true" />
              2. Difficulty &amp; Recency Weighting
            </h3>
            <p class="t-body-sm t-secondary">
              Harder items carry greater psychometric weight: <strong>Easy ×0.75</strong>, <strong>Medium ×1.00</strong>, and <strong>Hard ×1.35</strong>. Up to your 10 most recent full attempts per section are recency-weighted so recent improvement shows immediately.
            </p>
          </div>

          <div class="method-item">
            <h3>
              <CheckCircle2 :size="15" aria-hidden="true" />
              3. Overall Level Composite
            </h3>
            <p class="t-body-sm t-secondary">
              Overall CEFR combines evaluated sections with weights: <strong>Tryout TOEFL (30%)</strong>, <strong>Structure &amp; Written Expression (22%)</strong>, <strong>Reading (22%)</strong>, <strong>Grammar (10%)</strong>, <strong>Vocabulary (8%)</strong>, and <strong>Writing (8%)</strong> — normalized over sections with completed packs.
            </p>
          </div>

          <div class="method-item">
            <h3>
              <CheckCircle2 :size="15" aria-hidden="true" />
              4. Official ETS TOEFL ITP Projection
            </h3>
            <p class="t-body-sm t-secondary">
              Full 90-question Tryouts convert raw scores via official ETS Level 1 tables: <strong>Sec. 2 S&amp;WE</strong> (0–40 → <strong>20–68</strong>) and <strong>Sec. 3 Reading</strong> (0–50 → <strong>21–67</strong>), then project onto the <strong>310–677</strong> scale without Listening:
              <code>round(((S2 + S3) / 2) × 10)</code>.
            </p>
          </div>
        </div>

        <div class="cefr-table-wrap">
          <table class="cefr-table">
            <thead>
              <tr>
                <th>CEFR</th>
                <th>Description</th>
                <th>Weighted Index</th>
                <th>ETS TOEFL ITP Range</th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="band in cefrTable" :key="band.code">
                <td><AppBadge :tone="band.tone" :label="band.code" /></td>
                <td>{{ band.title }}</td>
                <td><strong>{{ band.indexRange }}</strong></td>
                <td>{{ band.toeflRange }}</td>
              </tr>
            </tbody>
          </table>
        </div>
      </div>

      <template #footer>
        <AppButton @click="howItWorksOpen = false">Got it</AppButton>
      </template>
    </AppModal>
  </template>
</template>

<style scoped>
.hero-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
}
.hero-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-5) var(--space-6);
}
.hero-card--cefr {
  border-left: 4px solid var(--action-primary);
}
.hero-card--toefl {
  border-left: 4px solid #d97706;
}
.hero-card__label {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  font-size: 13px;
  font-weight: 700;
  color: var(--text-secondary);
  text-transform: uppercase;
  letter-spacing: 0.04em;
}
.hero-card__main,
.hero-card__empty {
  display: flex;
  align-items: center;
  gap: var(--space-4);
}
.hero-card__grade {
  font-size: 40px;
  line-height: 44px;
  font-weight: 800;
  letter-spacing: -0.03em;
  color: var(--text-primary);
  flex: none;
}
.hero-card__grade--muted {
  color: var(--text-tertiary);
}
.hero-card__title {
  font-size: 16px;
  font-weight: 700;
  color: var(--text-primary);
  margin-bottom: 2px;
}
.stats-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-4);
}
.block {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
.block__title {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
}
.sec-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
}
.sec-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-5);
}
.sec-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-2);
}
.sec-card__title {
  font-size: 16px;
  line-height: 22px;
  font-weight: 700;
  color: var(--text-primary);
}
.sec-card__metrics {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-2);
  padding: var(--space-3);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.metric {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.metric strong {
  font-size: 15px;
  color: var(--text-primary);
}
.bar-track {
  height: 7px;
  border-radius: 999px;
  background: var(--bg-sunken, #e2e8f0);
  overflow: hidden;
}
.bar-fill {
  height: 100%;
  border-radius: 999px;
  transition: width 300ms ease;
}
.bar--high {
  background: #16a34a;
}
.bar--mid {
  background: var(--action-primary);
}
.bar--low {
  background: #d97706;
}
.bar--empty {
  background: transparent;
}
.tryout-note {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: var(--text-primary);
}
.excluded-note {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  color: #b45309;
}
.recent-mini {
  display: flex;
  flex-direction: column;
  gap: 6px;
  padding-top: var(--space-2);
  border-top: 1px solid var(--divider);
}
.recent-mini__row {
  display: flex;
  flex-direction: column;
  gap: 1px;
}
.recent-mini__link {
  font-size: 13px;
  font-weight: 600;
  color: var(--action-primary);
  text-decoration: none;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.recent-mini__link:hover {
  text-decoration: underline;
}
.sec-card__foot {
  margin-top: auto;
  padding-top: var(--space-2);
}
.method-modal {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  max-height: 62vh;
  overflow-y: auto;
  padding-right: 4px;
}
.method-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
}
.method-item {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.method-item h3 {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 14px;
  font-weight: 700;
  color: var(--text-primary);
}
.method-item code {
  padding: 1px 5px;
  border-radius: 4px;
  background: var(--bg-page);
  border: 1px solid var(--border-default);
  font-size: 12px;
}
.cefr-table-wrap {
  overflow-x: auto;
}
.cefr-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
}
.cefr-table th,
.cefr-table td {
  padding: 9px 12px;
  text-align: left;
  border-top: 1px solid var(--divider);
}
.cefr-table th {
  font-size: 12px;
  font-weight: 700;
  color: var(--text-secondary);
  background: var(--bg-page);
}
.retry {
  margin-top: var(--space-3);
}
@media (max-width: 900px) {
  .hero-grid,
  .sec-grid,
  .method-grid,
  .stats-grid {
    grid-template-columns: 1fr;
  }
}
</style>
