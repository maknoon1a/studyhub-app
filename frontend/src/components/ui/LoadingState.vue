<script setup lang="ts">
import { LoaderCircle } from 'lucide-vue-next'

defineProps<{ label: string }>()
</script>

<template>
  <div class="loading" role="status" aria-live="polite">
    <LoaderCircle class="loading__spinner" :size="24" :stroke-width="1.75" aria-hidden="true" />
    <span>{{ label }}</span>
  </div>
</template>

<style scoped>
.loading {
  display: flex;
  align-items: center;
  justify-content: center;
  gap: var(--space-3);
  padding: var(--space-10) var(--space-6);
  font-size: 14px;
  line-height: 20px;
  color: var(--text-secondary);
}
.loading__spinner {
  animation: spin 900ms linear infinite;
}
@keyframes spin {
  to {
    transform: rotate(360deg);
  }
}
</style>
