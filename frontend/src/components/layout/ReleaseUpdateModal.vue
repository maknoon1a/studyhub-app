<script setup lang="ts">
import { ref, watch } from 'vue'
import { CheckCircle2, Info, Sparkles } from 'lucide-vue-next'
import { studyHubApi } from '@/api/studyHub'
import { useAuthStore } from '@/stores/auth'
import { useToast } from '@/composables/useToast'
import { parseApiError } from '@/utils/apiError'
import AppButton from '@/components/ui/AppButton.vue'
import AppModal from '@/components/ui/AppModal.vue'

const NOTICE_PREF_KEY = 'announcement-scoring-v2'

const auth = useAuthStore()
const toast = useToast()

const open = ref(false)
const saving = ref(false)
const checkedUserId = ref<string | null>(null)

async function checkNotice(userId: string) {
  if (checkedUserId.value === userId) return
  checkedUserId.value = userId
  try {
    const prefs = await studyHubApi.listPreferences()
    const raw = prefs[NOTICE_PREF_KEY]
    if (raw && typeof raw === 'object' && (raw as { dismissed?: unknown }).dismissed === false) {
      open.value = true
    }
  } catch {
    // Allow retry on next navigation/reload if the initial preferences fetch failed.
    checkedUserId.value = null
  }
}

watch(
  () => (auth.isAuthenticated ? auth.user?.id ?? null : null),
  (userId) => {
    if (!userId) {
      open.value = false
      checkedUserId.value = null
      return
    }
    void checkNotice(userId)
  },
  { immediate: true },
)

async function acknowledge() {
  if (saving.value) return
  saving.value = true
  try {
    await studyHubApi.putPreference(NOTICE_PREF_KEY, {
      dismissed: true,
      dismissedAt: new Date().toISOString(),
    })
    open.value = false
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to save acknowledgement. Please try again.').message)
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <AppModal
    v-model:open="open"
    title="Practice System Update"
    description="We updated how Latihan Materi, Latihan Slide, and Studi Kasus sets are structured and scored."
    :persistent="true"
    :busy="saving"
    size="md"
  >
    <div class="notice">
      <div class="notice__safe" role="status">
        <CheckCircle2 :size="18" :stroke-width="2" class="notice__safe-icon" aria-hidden="true" />
        <p>
          <strong>Your progress is safe.</strong> None of your completed attempts or saved history
          were reset. Past attempts keep the exact questions you took; the new questions only appear
          when you start a new attempt.
        </p>
      </div>

      <div class="notice__section">
        <p class="notice__heading">
          <Sparkles :size="15" :stroke-width="2" aria-hidden="true" />
          What&apos;s new in Latihan Materi / Latihan Slide
        </p>
        <ul class="notice__list">
          <li>
            <strong>Essays are now optional &amp; self-graded only:</strong> In mixed practice sets
            (<em>KASDAD Latihan Slide</em>, <em>JARKOMDAT Latihan Slide</em>, and
            <em>ANAP Latihan Materi / Studi Kasus</em>), essay questions no longer count toward your
            total score. You can still answer them and self-grade against the reference rubric at
            the end.
          </li>
          <li>
            <strong>True / False is scored 100% on your True or False choice:</strong> Written
            explanations do not affect your score or block submission — review and self-grade your
            reasoning on the results page afterward.
          </li>
          <li>
            <strong>+2 new auto-graded questions (exact 100 points):</strong> Every slide/material
            set now includes 2 additional scored questions so auto-graded questions total exactly
            <strong>100 points</strong> (plus 2 optional essays).
          </li>
          <li>
            <strong>Updated JARKOMDAT worksheet labels:</strong> <em>Latihan SCELE 4 &amp; 5</em>
            have been renamed to <strong>Latihan Generated 1 &amp; 2</strong> to distinguish them
            from official SCELE sets (1–3).
          </li>
        </ul>
      </div>

      <p class="notice__footnote">
        <Info :size="14" :stroke-width="1.9" aria-hidden="true" />
        Opening an older completed attempt will display its score using the updated scoring rules
        without penalizing you for the newly added questions.
      </p>
    </div>

    <template #footer>
      <AppButton :loading="saving" loading-text="Saving…" @click="acknowledge">
        OK, Got it
      </AppButton>
    </template>
  </AppModal>
</template>

<style scoped>
.notice {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
.notice__safe {
  display: flex;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  background: var(--status-success-bg, #ecfdf5);
  border: 1px solid var(--status-success-border, #a7f3d0);
  color: var(--text-primary);
  font-size: 14px;
  line-height: 21px;
}
.notice__safe-icon {
  flex: 0 0 auto;
  margin-top: 2px;
  color: var(--status-success, #059669);
}
.notice__section {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.notice__heading {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}
.notice__list {
  margin: 0;
  padding-left: 20px;
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  font-size: 14px;
  line-height: 21px;
  color: var(--text-secondary);
}
.notice__list strong {
  color: var(--text-primary);
}
.notice__footnote {
  display: flex;
  align-items: flex-start;
  gap: var(--space-2);
  font-size: 13px;
  line-height: 19px;
  color: var(--text-tertiary);
}
.notice__footnote svg {
  flex: 0 0 auto;
  margin-top: 2px;
}
</style>
