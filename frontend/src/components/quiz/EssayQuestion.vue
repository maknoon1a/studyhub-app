<script setup lang="ts">
import { computed } from 'vue'
import type { EssayQuestion } from '@/schemas/question.schema'
import type { EssayAnswer } from '@/schemas/attempt.schema'

const props = defineProps<{
  question: EssayQuestion
  answer: EssayAnswer
  disabled?: boolean
}>()

const emit = defineEmits<{ update: [value: EssayAnswer] }>()

const wordCount = computed(() => {
  const trimmed = props.answer.text.trim()
  if (!trimmed) return 0
  return trimmed.split(/\s+/).length
})

function onInput(event: Event) {
  if (props.disabled) return
  emit('update', { text: (event.target as HTMLTextAreaElement).value })
}
</script>

<template>
  <div class="essay">
    <div class="essay__meta">
      <span class="t-caption t-secondary">Essay response</span>
      <span class="t-caption t-secondary">{{ wordCount }} words</span>
    </div>
    <textarea
      :value="answer.text"
      :rows="question.minRows ?? 7"
      :disabled="disabled"
      :placeholder="question.placeholder ?? 'Write your answer and explanation here…'"
      aria-label="Essay response"
      class="essay__area"
      @input="onInput"
    />
  </div>
</template>

<style scoped>
.essay {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.essay__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: var(--space-2) var(--space-3);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.essay__area {
  width: 100%;
  min-height: 168px;
  padding: var(--space-3) var(--space-4);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  font-family: inherit;
  font-size: 15px;
  line-height: 24px;
  color: var(--text-primary);
  resize: vertical;
}
.essay__area:focus {
  outline: none;
  border: 2px solid var(--action-primary);
}
.essay__area:disabled {
  background: var(--bg-page);
  opacity: 0.75;
  cursor: not-allowed;
}
</style>
