<script setup lang="ts">
import { RouterLink, type RouteLocationRaw } from 'vue-router'
import { ChevronLeft } from 'lucide-vue-next'

defineProps<{ to: RouteLocationRaw; label: string }>()
</script>

<template>
  <RouterLink :to="to" class="back">
    <ChevronLeft :size="20" :stroke-width="1.75" aria-hidden="true" />
    <span>{{ label }}</span>
  </RouterLink>
</template>

<style scoped>
.back {
  align-self: flex-start;
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  min-height: 44px;
  padding: 0 var(--space-3) 0 var(--space-2);
  margin-left: calc(var(--space-2) * -1);
  border-radius: var(--radius-md);
  font-size: 16px;
  line-height: 24px;
  font-weight: 600;
  color: var(--action-primary);
  text-decoration: none;
}
.back:hover {
  background: var(--action-primary-subtle);
  color: var(--action-primary-hover);
}
.back:active {
  color: var(--action-primary-pressed);
}
</style>
