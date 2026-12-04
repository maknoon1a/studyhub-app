<script setup lang="ts">
import { Flag, Send } from 'lucide-vue-next'
import type { QuestionAnswerState } from '@/domain/grading'
import AppButton from '@/components/ui/AppButton.vue'

export interface NavSlot {
  id: string
  index: number
  state: QuestionAnswerState
  flagged: boolean
}

defineProps<{
  slots: NavSlot[]
  currentIndex: number
  disabled?: boolean
  embedded?: boolean
}>()

const emit = defineEmits<{
  jump: [index: number]
  submit: []
}>()
</script>

<template>
  <aside class="nav-card" :class="embedded ? 'nav-card--embedded' : 'panel'" aria-label="Question navigator">
    <div class="nav-card__head">
      <h2 v-if="!embedded" class="t-h5">Question Navigator</h2>
      <span class="t-caption t-secondary">
        {{ slots.filter((s) => s.state === 'answered').length }}/{{ slots.length }} answered
      </span>
    </div>

    <div class="nav-grid" role="list">
      <button
        v-for="slot in slots"
        :key="slot.id"
        type="button"
        class="nav-tile"
        :class="[
          `nav-tile--${slot.state}`,
          { 'nav-tile--current': slot.index === currentIndex, 'nav-tile--flagged': slot.flagged },
        ]"
        :aria-current="slot.index === currentIndex ? 'step' : undefined"
        :aria-label="`Question ${slot.index + 1}, ${slot.state === 'answered' ? 'answered' : slot.state === 'partial' ? 'partial' : slot.state === 'missing_reason' ? 'needs reason' : 'unanswered'}${slot.flagged ? ', flagged' : ''}`"
        @click="emit('jump', slot.index)"
      >
        <span>{{ slot.index + 1 }}</span>
        <Flag v-if="slot.flagged" class="nav-tile__flag" :size="10" :stroke-width="2.5" aria-hidden="true" />
      </button>
    </div>

    <ul class="nav-legend" aria-hidden="true">
      <li><span class="dot dot--answered" /> Answered</li>
      <li><span class="dot dot--partial" /> Partial</li>
      <li><span class="dot dot--unanswered" /> Unanswered</li>
      <li><span class="dot dot--flagged" /> Flagged</li>
    </ul>

    <AppButton :icon="Send" size="sm" block :disabled="disabled" @click="emit('submit')">
      Submit
    </AppButton>
  </aside>
</template>

<style scoped>
.nav-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-4);
}
.nav-card--embedded {
  padding: 0;
}
.nav-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}
.nav-grid {
  display: grid;
  grid-template-columns: repeat(5, minmax(0, 1fr));
  gap: 6px;
}
.nav-tile {
  position: relative;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  height: 38px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  font-size: 13px;
  font-weight: 700;
  font-variant-numeric: tabular-nums;
  color: var(--text-primary);
  transition:
    border-color 120ms ease,
    background-color 120ms ease;
}
.nav-tile:hover {
  border-color: var(--action-primary);
}
.nav-tile--answered {
  background: var(--success-subtle);
  border-color: var(--success);
  color: var(--success);
}
.nav-tile--partial,
.nav-tile--missing_reason {
  background: var(--warning-subtle);
  border-color: var(--warning);
  color: var(--warning);
}
.nav-tile--current {
  box-shadow: 0 0 0 2px var(--action-primary);
  border-color: var(--action-primary);
}
.nav-tile__flag {
  position: absolute;
  top: 2px;
  right: 2px;
  color: var(--brand-merah);
}
.nav-legend {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 6px var(--space-2);
  margin: 0;
  padding: 0;
  list-style: none;
  font-size: 12px;
  line-height: 16px;
  color: var(--text-secondary);
}
.nav-legend li {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.dot {
  width: 10px;
  height: 10px;
  border-radius: 3px;
  border: 1px solid var(--border-default);
  background: var(--bg-surface);
  flex: none;
}
.dot--answered {
  background: var(--success-subtle);
  border-color: var(--success);
}
.dot--partial {
  background: var(--warning-subtle);
  border-color: var(--warning);
}
.dot--flagged {
  background: var(--brand-merah-subtle);
  border-color: var(--brand-merah);
}
</style>
