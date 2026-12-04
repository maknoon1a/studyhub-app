<script setup lang="ts">
import type { Component } from 'vue'

defineProps<{ icon: Component; title: string }>()
</script>

<template>
  <div class="empty" role="status">
    <component :is="icon" class="empty__icon" :size="32" :stroke-width="1.75" aria-hidden="true" />
    <p class="empty__title">{{ title }}</p>
    <p v-if="$slots.default" class="empty__text"><slot /></p>
    <div v-if="$slots.action" class="empty__action"><slot name="action" /></div>
  </div>
</template>

<style scoped>
.empty {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-2);
  padding: var(--space-10) var(--space-6);
  text-align: center;
}
.empty__icon {
  color: var(--text-secondary);
  margin-bottom: var(--space-2);
}
.empty__title {
  font-size: 16px;
  line-height: 24px;
  font-weight: 700;
}
.empty__text {
  max-width: 420px;
  font-size: 14px;
  line-height: 20px;
  color: var(--text-secondary);
}
.empty__action {
  margin-top: var(--space-3);
}
</style>
