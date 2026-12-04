<script setup lang="ts">
import { RouterLink, type RouteLocationRaw } from 'vue-router'
import { ChevronRight } from 'lucide-vue-next'

defineProps<{ label: string; value: string; caption?: string; to?: RouteLocationRaw }>()
</script>

<template>
  <RouterLink v-if="to" :to="to" class="stat stat--link">
    <span class="stat__top">
      <span class="stat__label">{{ label }}</span>
      <ChevronRight :size="20" :stroke-width="1.75" aria-hidden="true" />
    </span>
    <span class="stat__value">{{ value }}</span>
    <span v-if="caption" class="stat__caption">{{ caption }}</span>
  </RouterLink>
  <div v-else class="stat">
    <span class="stat__top">
      <span class="stat__label">{{ label }}</span>
    </span>
    <span class="stat__value">{{ value }}</span>
    <span v-if="caption" class="stat__caption">{{ caption }}</span>
  </div>
</template>

<style scoped>
.stat {
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
  min-width: 0;
  min-height: 120px;
  padding: var(--space-5);
  background: var(--bg-surface);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-lg);
  color: var(--text-primary);
  text-decoration: none;
}
.stat--link {
  transition: border-color 120ms ease;
}
.stat--link:hover {
  border-color: var(--action-primary);
  color: var(--text-primary);
}
.stat--link:active {
  background: var(--action-primary-subtle);
}
.stat--link:focus-visible {
  outline: 2px solid var(--focus-ring);
  outline-offset: 2px;
}
.stat__top {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  color: var(--text-secondary);
}
.stat__label {
  flex: 1 1 auto;
  min-width: 0;
  font-size: 14px;
  line-height: 20px;
  font-weight: 600;
}
.stat__value {
  font-size: 28px;
  line-height: 36px;
  font-weight: 700;
  letter-spacing: -0.28px;
  font-variant-numeric: tabular-nums;
  overflow-wrap: anywhere;
}
.stat__caption {
  font-size: 12px;
  line-height: 16px;
  font-weight: 500;
  letter-spacing: 0.12px;
  color: var(--text-secondary);
}
</style>
