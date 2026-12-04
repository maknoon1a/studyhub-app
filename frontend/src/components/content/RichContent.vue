<script setup lang="ts">
import { computed } from 'vue'
import { renderRichHtml } from '@/domain/markdown'

const props = withDefaults(defineProps<{ content: string; inline?: boolean }>(), {
  inline: false,
})

const html = computed(() => renderRichHtml(props.content, props.inline))
</script>

<template>
  <!-- eslint-disable-next-line vue/no-v-html -->
  <span v-if="inline" class="rich rich--inline" v-html="html" />
  <!-- eslint-disable-next-line vue/no-v-html -->
  <div v-else class="rich" v-html="html" />
</template>

<style scoped>
.rich {
  font-size: 16px;
  line-height: 26px;
  color: var(--text-primary);
  overflow-wrap: break-word;
  min-width: 0;
}
.rich--inline {
  display: inline;
  line-height: inherit;
}
.rich :deep(p + p),
.rich :deep(p + ul),
.rich :deep(p + ol),
.rich :deep(ul + p),
.rich :deep(ol + p) {
  margin-top: var(--space-3);
}
.rich :deep(h3),
.rich :deep(h4),
.rich :deep(h5) {
  margin-top: var(--space-4);
  margin-bottom: var(--space-2);
  font-weight: 700;
  color: var(--text-primary);
}
.rich :deep(h3:first-child),
.rich :deep(h4:first-child) {
  margin-top: 0;
}
.rich :deep(ul),
.rich :deep(ol) {
  margin: var(--space-2) 0;
  padding-left: var(--space-5);
}
.rich :deep(li + li) {
  margin-top: var(--space-1);
}
.rich :deep(code) {
  padding: 1px 6px;
  border-radius: var(--radius-sm);
  background: var(--bg-page);
  border: 1px solid var(--divider);
  font-family: ui-monospace, 'Cascadia Code', Consolas, monospace;
  font-size: 0.88em;
}
.rich :deep(pre) {
  margin: var(--space-3) 0;
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  border: 1px solid var(--border-default);
  overflow-x: auto;
}
.rich :deep(pre code) {
  padding: 0;
  border: 0;
  background: transparent;
}
.rich :deep(hr) {
  margin: var(--space-5) 0;
  border: 0;
  border-top: 1px solid var(--border-default);
}
.rich :deep(blockquote) {
  margin: var(--space-3) 0;
  padding: var(--space-3) var(--space-4);
  border-left: 3px solid var(--action-primary);
  border-radius: 0 var(--radius-md) var(--radius-md) 0;
  background: var(--bg-page);
  color: var(--text-secondary);
}
.rich :deep(.math-block) {
  margin: var(--space-3) 0;
  padding: var(--space-2) 0;
  overflow-x: auto;
  overflow-y: hidden;
  max-width: 100%;
}
.rich :deep(.katex-display) {
  margin: 0;
}
.rich :deep(.katex svg) {
  display: inline;
  max-width: none;
}
.rich :deep(table) {
  width: 100%;
  margin: var(--space-3) 0;
  border-collapse: collapse;
  font-size: 14px;
}
.rich :deep(th),
.rich :deep(td) {
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--border-default);
  text-align: left;
}
.rich :deep(th) {
  background: var(--bg-page);
  font-weight: 600;
}
</style>
