<script setup lang="ts">
import { nextTick } from 'vue'

const props = defineProps<{ tabs: { id: string; label: string }[]; label: string }>()
const active = defineModel<string>({ required: true })

// Pola tab WAI-ARIA: panah kiri/kanan berpindah tab, Home/End ke ujung.
function onKeydown(event: KeyboardEvent, index: number) {
  const last = props.tabs.length - 1
  const map: Record<string, number> = {
    ArrowRight: index === last ? 0 : index + 1,
    ArrowLeft: index === 0 ? last : index - 1,
    Home: 0,
    End: last,
  }
  const next = map[event.key]
  if (next === undefined) return
  event.preventDefault()
  const tab = props.tabs[next]
  if (!tab) return
  active.value = tab.id
  nextTick(() => document.getElementById(`tab-${tab.id}`)?.focus())
}
</script>

<template>
  <div class="tabs" role="tablist" :aria-label="label">
    <button
      v-for="(tab, index) in tabs"
      :id="`tab-${tab.id}`"
      :key="tab.id"
      type="button"
      role="tab"
      class="tabs__tab"
      :class="{ 'is-active': active === tab.id }"
      :aria-selected="active === tab.id"
      :aria-controls="`panel-${tab.id}`"
      :tabindex="active === tab.id ? 0 : -1"
      @click="active = tab.id"
      @keydown="onKeydown($event, index)"
    >
      {{ tab.label }}
    </button>
  </div>
</template>

<style scoped>
.tabs {
  display: flex;
  gap: var(--space-1);
  border-bottom: 1px solid var(--border-default);
  overflow-x: auto;
}
.tabs__tab {
  flex: none;
  min-height: 48px;
  padding: 0 var(--space-4);
  border: 0;
  border-bottom: 3px solid transparent;
  background: transparent;
  font-size: 16px;
  line-height: 24px;
  font-weight: 600;
  color: var(--text-secondary);
}
.tabs__tab:hover {
  color: var(--text-primary);
  background: var(--bg-page);
}
.tabs__tab.is-active {
  color: var(--action-primary);
  border-bottom-color: var(--action-primary);
}
.tabs__tab:focus-visible {
  outline: 2px solid var(--focus-ring);
  outline-offset: -2px;
}
</style>
