<script setup lang="ts">
import { computed, type Component } from 'vue'
import { RouterLink, type RouteLocationRaw } from 'vue-router'
import { LoaderCircle } from 'lucide-vue-next'

const props = withDefaults(
  defineProps<{
    variant?: 'primary' | 'secondary' | 'tertiary' | 'destructive'
    size?: 'md' | 'sm'
    type?: 'button' | 'submit'
    icon?: Component
    rightIcon?: Component
    loading?: boolean
    loadingText?: string
    disabled?: boolean
    block?: boolean
    to?: RouteLocationRaw
  }>(),
  { variant: 'primary', size: 'md', type: 'button', loading: false, disabled: false, block: false },
)

const classes = computed(() => [
  'btn',
  `btn--${props.variant}`,
  `btn--${props.size}`,
  { 'btn--block': props.block, 'btn--loading': props.loading },
])
const iconSize = computed(() => (props.size === 'sm' ? 16 : 20))
</script>

<template>
  <RouterLink v-if="to && !disabled" :to="to" :class="classes">
    <component :is="icon" v-if="icon" :size="iconSize" :stroke-width="1.75" aria-hidden="true" />
    <span><slot /></span>
    <component :is="rightIcon" v-if="rightIcon" :size="iconSize" :stroke-width="1.75" aria-hidden="true" />
  </RouterLink>
  <button
    v-else
    :type="type"
    :class="classes"
    :disabled="disabled || loading"
    :aria-busy="loading || undefined"
  >
    <LoaderCircle
      v-if="loading"
      class="btn__spinner"
      :size="iconSize"
      :stroke-width="1.75"
      aria-hidden="true"
    />
    <component
      :is="icon"
      v-else-if="icon"
      :size="iconSize"
      :stroke-width="1.75"
      aria-hidden="true"
    />
    <span v-if="loading && loadingText">{{ loadingText }}</span>
    <span v-else><slot /></span>
    <component
      :is="rightIcon"
      v-if="rightIcon && !loading"
      :size="iconSize"
      :stroke-width="1.75"
      aria-hidden="true"
    />
  </button>
</template>

<style scoped>
.btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: var(--space-2);
  height: var(--size-control-md);
  padding: 0 var(--space-5);
  border: 1px solid transparent;
  border-radius: var(--radius-md);
  font-size: 16px;
  line-height: 24px;
  font-weight: 600;
  letter-spacing: 0.08px;
  text-decoration: none;
  white-space: nowrap;
  transition:
    background-color 120ms ease,
    border-color 120ms ease,
    color 120ms ease;
}
.btn--sm {
  height: var(--size-control-sm);
  padding: 0 var(--space-3);
  font-size: 14px;
  line-height: 20px;
  letter-spacing: 0.07px;
}
/* Layar sentuh: tombol kecil tetap mencapai target sentuh 44px. */
@media (pointer: coarse) {
  .btn--sm {
    height: 44px;
  }
}
.btn--block {
  width: 100%;
}
.btn:focus-visible {
  outline: 2px solid var(--focus-ring);
  outline-offset: 2px;
}

.btn--primary {
  background: var(--action-primary);
  color: var(--text-on-primary);
}
.btn--primary:hover:not(:disabled) {
  background: var(--action-primary-hover);
  color: var(--text-on-primary);
}
.btn--primary:active:not(:disabled) {
  background: var(--action-primary-pressed);
}

.btn--secondary {
  background: var(--bg-surface);
  border-color: var(--action-primary);
  color: var(--action-primary);
}
.btn--secondary:hover:not(:disabled) {
  background: var(--action-primary-subtle);
  color: var(--action-primary-hover);
}
.btn--secondary:active:not(:disabled) {
  background: var(--action-primary-subtle);
  border-color: var(--action-primary-pressed);
  color: var(--action-primary-pressed);
}

.btn--tertiary {
  background: transparent;
  color: var(--action-primary);
}
.btn--tertiary:hover:not(:disabled) {
  background: var(--action-primary-subtle);
  color: var(--action-primary-hover);
}
.btn--tertiary:active:not(:disabled) {
  color: var(--action-primary-pressed);
}

.btn--destructive {
  background: var(--error);
  color: var(--on-error);
}
.btn--destructive:hover:not(:disabled) {
  background: var(--error-hover);
  color: var(--on-error);
}

.btn:disabled:not(.btn--loading) {
  background: var(--bg-sunken);
  border-color: transparent;
  color: var(--text-disabled);
}
.btn--tertiary:disabled:not(.btn--loading) {
  background: transparent;
}
.btn--loading {
  cursor: progress;
}

.btn__spinner {
  animation: btn-spin 900ms linear infinite;
}
@keyframes btn-spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
