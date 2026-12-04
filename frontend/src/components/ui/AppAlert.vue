<script setup lang="ts">
import { computed } from 'vue'
import { CircleCheck, CircleX, Info, TriangleAlert } from 'lucide-vue-next'

const props = withDefaults(
  defineProps<{
    tone?: 'info' | 'success' | 'warning' | 'error'
    title: string
  }>(),
  { tone: 'info' },
)

const icon = computed(
  () => ({ info: Info, success: CircleCheck, warning: TriangleAlert, error: CircleX })[props.tone],
)
// Error dan warning dibacakan langsung oleh pembaca layar.
const role = computed(() =>
  props.tone === 'error' || props.tone === 'warning' ? 'alert' : 'status',
)
</script>

<template>
  <div class="alert" :class="`alert--${tone}`" :role="role">
    <component :is="icon" class="alert__icon" :size="20" :stroke-width="1.75" aria-hidden="true" />
    <div class="alert__body">
      <p class="alert__title">{{ title }}</p>
      <div v-if="$slots.default" class="alert__text"><slot /></div>
    </div>
  </div>
</template>

<style scoped>
.alert {
  display: flex;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-4);
  border: 1px solid;
  border-radius: var(--radius-md);
  color: var(--text-primary);
}
.alert--info {
  background: var(--info-subtle);
  border-color: var(--info);
}
.alert--success {
  background: var(--success-subtle);
  border-color: var(--success);
}
.alert--warning {
  background: var(--warning-subtle);
  border-color: var(--warning);
}
.alert--error {
  background: var(--error-subtle);
  border-color: var(--error);
}
.alert__icon {
  flex: none;
  margin-top: 2px;
}
.alert--info .alert__icon {
  color: var(--info);
}
.alert--success .alert__icon {
  color: var(--success);
}
.alert--warning .alert__icon {
  color: var(--warning);
}
.alert--error .alert__icon {
  color: var(--error);
}
.alert__body {
  display: flex;
  flex-direction: column;
  gap: 2px;
  min-width: 0;
}
.alert__title {
  font-size: 16px;
  line-height: 24px;
  font-weight: 700;
}
.alert__text {
  font-size: 14px;
  line-height: 20px;
}
.alert__text :deep(ul) {
  margin: var(--space-1) 0 0;
  padding-left: var(--space-5);
}
</style>
