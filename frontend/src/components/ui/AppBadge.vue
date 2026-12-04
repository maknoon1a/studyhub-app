<script setup lang="ts">
import { computed } from 'vue'
import { Check, CircleX, Info, TriangleAlert, X } from 'lucide-vue-next'

export type BadgeTone = 'neutral' | 'success' | 'warning' | 'error' | 'info' | 'outline'

const props = withDefaults(defineProps<{ tone?: BadgeTone; label: string }>(), { tone: 'neutral' })

// Tone Outline tanpa ikon: label sumber/kategori, bukan status (catatan komponen Badge di Figma).
const icon = computed(
  () =>
    ({
      neutral: X,
      success: Check,
      warning: TriangleAlert,
      error: CircleX,
      info: Info,
      outline: null,
    })[props.tone],
)
</script>

<template>
  <span class="badge" :class="`badge--${tone}`">
    <component :is="icon" v-if="icon" :size="14" :stroke-width="2" aria-hidden="true" />
    {{ label }}
  </span>
</template>

<style scoped>
.badge {
  display: inline-flex;
  align-items: center;
  gap: var(--space-1);
  min-height: 24px;
  padding: 2px var(--space-2);
  border-radius: var(--radius-sm);
  font-size: 12px;
  line-height: 16px;
  font-weight: 500;
  letter-spacing: 0.12px;
  white-space: nowrap;
}
.badge--neutral {
  background: var(--bg-sunken);
  color: var(--text-secondary);
}
.badge--success {
  background: var(--success-subtle);
  color: var(--success);
}
.badge--warning {
  background: var(--warning-subtle);
  color: var(--warning);
}
.badge--error {
  background: var(--error-subtle);
  color: var(--error);
}
.badge--info {
  background: var(--info-subtle);
  color: var(--info);
}
.badge--outline {
  background: var(--bg-surface);
  border: 1px solid var(--border-strong);
  color: var(--text-primary);
}
</style>
