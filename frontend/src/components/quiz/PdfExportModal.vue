<script setup lang="ts">
import { ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { CheckSquare, ClipboardCheck, FileText, Printer } from 'lucide-vue-next'
import AppButton from '@/components/ui/AppButton.vue'
import AppModal from '@/components/ui/AppModal.vue'

export type PdfExportMode = 'blank' | 'key' | 'result'

const props = withDefaults(
  defineProps<{
    packageId: string
    packageTitle: string
    attemptId?: string | null
    defaultMode?: PdfExportMode
  }>(),
  { attemptId: null, defaultMode: 'blank' },
)

const open = defineModel<boolean>('open', { required: true })
const router = useRouter()

const mode = ref<PdfExportMode>(props.defaultMode)
const includeScratchpad = ref(true)
const autoPrint = ref(false)

watch(open, (val) => {
  if (val) {
    mode.value = props.attemptId ? props.defaultMode : props.defaultMode === 'result' ? 'blank' : props.defaultMode
  }
})

function openPreview() {
  open.value = false
  if (mode.value === 'result' && props.attemptId) {
    void router.push({
      name: 'print-attempt',
      params: { attemptId: props.attemptId },
      query: autoPrint.value ? { autoprint: '1' } : undefined,
    })
    return
  }
  void router.push({
    name: 'print-package',
    params: { packageId: props.packageId },
    query: {
      mode: mode.value === 'key' ? 'key' : 'blank',
      scratchpad: mode.value === 'blank' && includeScratchpad.value ? '1' : '0',
      ...(autoPrint.value ? { autoprint: '1' } : {}),
    },
  })
}
</script>

<template>
  <AppModal
    v-model:open="open"
    title="Export PDF (A4)"
  >
    <div class="modes" role="radiogroup" aria-label="PDF document mode">
      <label class="mode-card" :class="{ 'mode-card--active': mode === 'blank' }">
        <input v-model="mode" type="radio" value="blank" class="mode-card__radio" />
        <FileText :size="20" :stroke-width="1.75" class="mode-card__icon" aria-hidden="true" />
        <div class="mode-card__text">
          <strong>Blank Worksheet</strong>
          <span>Printable question sheet without answers</span>
        </div>
      </label>

      <label class="mode-card" :class="{ 'mode-card--active': mode === 'key' }">
        <input v-model="mode" type="radio" value="key" class="mode-card__radio" />
        <CheckSquare :size="20" :stroke-width="1.75" class="mode-card__icon" aria-hidden="true" />
        <div class="mode-card__text">
          <strong>Questions + Key + Explanations</strong>
          <span>Answer key and worked step-by-step solutions</span>
        </div>
      </label>

      <label
        v-if="attemptId"
        class="mode-card"
        :class="{ 'mode-card--active': mode === 'result' }"
      >
        <input v-model="mode" type="radio" value="result" class="mode-card__radio" />
        <ClipboardCheck :size="20" :stroke-width="1.75" class="mode-card__icon" aria-hidden="true" />
        <div class="mode-card__text">
          <strong>Attempt Results</strong>
          <span>Your score, submitted answers, and explanations</span>
        </div>
      </label>
    </div>

    <div v-if="mode === 'blank'" class="opts">
      <label class="opt-check">
        <input v-model="includeScratchpad" type="checkbox" class="selection-checkbox" />
        <span>Include scratchpad space</span>
      </label>
    </div>

    <div class="opts">
      <label class="opt-check">
        <input v-model="autoPrint" type="checkbox" class="selection-checkbox" />
        <span>Open print dialog immediately</span>
      </label>
    </div>

    <template #footer>
      <AppButton variant="secondary" @click="open = false">Cancel</AppButton>
      <AppButton :icon="Printer" @click="openPreview">Preview A4</AppButton>
    </template>
  </AppModal>
</template>

<style scoped>
.modes {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.mode-card {
  display: flex;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  cursor: pointer;
  transition:
    border-color 120ms ease,
    background-color 120ms ease;
}
.mode-card:hover {
  border-color: var(--action-primary);
  background: var(--bg-page);
}
.mode-card--active {
  border-color: var(--action-primary);
  background: var(--action-primary-subtle);
}
.mode-card__radio {
  margin-top: 3px;
  width: 17px;
  height: 17px;
  accent-color: var(--action-primary);
  flex: none;
}
.mode-card__icon {
  margin-top: 2px;
  color: var(--action-primary);
  flex: none;
}
.mode-card__text {
  display: flex;
  flex-direction: column;
  gap: 2px;
  font-size: 13px;
  line-height: 18px;
  color: var(--text-secondary);
}
.mode-card__text strong {
  font-size: 14px;
  line-height: 20px;
  color: var(--text-primary);
}
.opts {
  padding: var(--space-2) var(--space-3);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.opt-check {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  font-size: 14px;
  line-height: 20px;
  cursor: pointer;
}
</style>
