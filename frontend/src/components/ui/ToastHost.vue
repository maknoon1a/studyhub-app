<script setup lang="ts">
import { CircleCheck, CircleX, X } from 'lucide-vue-next'
import { useToast } from '@/composables/useToast'

const toast = useToast()
</script>

<template>
  <div class="toasts" aria-live="polite" aria-atomic="false">
    <div
      v-for="item in toast.state.items"
      :key="item.id"
      class="toast"
      :class="`toast--${item.tone}`"
      :role="item.tone === 'error' ? 'alert' : 'status'"
      @mouseenter="toast.pause(item.id)"
      @mouseleave="toast.resume(item.id)"
      @focusin="toast.pause(item.id)"
      @focusout="toast.resume(item.id)"
    >
      <CircleCheck
        v-if="item.tone === 'success'"
        class="toast__icon"
        :size="20"
        :stroke-width="1.75"
        aria-hidden="true"
      />
      <CircleX v-else class="toast__icon" :size="20" :stroke-width="1.75" aria-hidden="true" />
      <p class="toast__message">{{ item.message }}</p>
      <button
        type="button"
        class="toast__close"
        aria-label="Dismiss notification"
        @click="toast.dismiss(item.id)"
      >
        <X :size="20" :stroke-width="1.75" aria-hidden="true" />
      </button>
    </div>
  </div>
</template>

<style scoped>
.toasts {
  position: fixed;
  right: var(--space-6);
  bottom: var(--space-6);
  z-index: 60;
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  width: min(400px, calc(100vw - 32px));
  pointer-events: none;
}
.toast {
  display: flex;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-3) var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  box-shadow: var(--shadow-2);
  pointer-events: auto;
}
.toast--success {
  background: var(--text-primary);
  color: var(--text-on-primary);
}
.toast--error {
  background: var(--error);
  color: var(--on-error);
}
.toast__icon {
  flex: none;
  margin-top: 2px;
}
.toast__message {
  flex: 1 1 auto;
  min-width: 0;
  font-size: 14px;
  line-height: 20px;
  padding-top: 2px;
}
.toast__close {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  margin: -10px -6px -10px 0;
  border: 0;
  border-radius: var(--radius-md);
  background: transparent;
  color: inherit;
}
.toast__close:hover {
  background: rgba(255, 255, 255, 0.16);
}
.toast__close:focus-visible {
  outline: 2px solid var(--text-on-primary);
  outline-offset: -4px;
}
@media (max-width: 640px) {
  .toasts {
    right: var(--space-4);
    bottom: var(--space-4);
  }
}
</style>
