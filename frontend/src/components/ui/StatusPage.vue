<script setup lang="ts">
import type { Component } from 'vue'
import type { RouteLocationRaw } from 'vue-router'
import AppButton from './AppButton.vue'

defineProps<{
  code: string
  icon: Component
  title: string
  actionLabel: string
  actionTo: RouteLocationRaw
}>()
</script>

<template>
  <section class="status" :aria-labelledby="`status-${code}`">
    <p class="status__code" aria-hidden="true">{{ code }}</p>
    <component :is="icon" class="status__icon" :size="32" :stroke-width="1.75" aria-hidden="true" />
    <h1 :id="`status-${code}`" class="status__title">
      <span class="visually-hidden">{{ code }}: </span>{{ title }}
    </h1>
    <p class="status__text"><slot /></p>
    <AppButton :to="actionTo">{{ actionLabel }}</AppButton>
  </section>
</template>

<style scoped>
.status {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-4);
  max-width: 440px;
  margin: 0 auto;
  padding: var(--space-20) var(--space-4);
  text-align: center;
}
.status__code {
  font-size: 40px;
  line-height: 48px;
  font-weight: 700;
  letter-spacing: -0.4px;
  color: var(--text-tertiary);
  margin-bottom: var(--space-4);
}
.status__icon {
  color: var(--text-secondary);
}
.status__title {
  font-size: 18px;
  line-height: 26px;
  font-weight: 600;
}
.status__text {
  font-size: 16px;
  line-height: 24px;
  color: var(--text-secondary);
  margin-bottom: var(--space-2);
}
@media (max-width: 640px) {
  .status {
    padding: var(--space-12) var(--space-4);
  }
}
</style>
