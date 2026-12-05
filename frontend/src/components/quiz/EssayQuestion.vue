<script setup lang="ts">
import { computed } from 'vue'
import { Info } from 'lucide-vue-next'
import type { EssayQuestion } from '@/schemas/question.schema'
import type { EssayAnswer } from '@/schemas/attempt.schema'

const props = withDefaults(
  defineProps<{
    question: EssayQuestion
    answer: EssayAnswer
    disabled?: boolean
    optional?: boolean
  }>(),
  {
    optional: true,
  },
)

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
    <p class="essay__notice" :class="{ 'essay__notice--scored': !optional }" role="note">
      <Info :size="15" :stroke-width="2" aria-hidden="true" />
      <span v-if="optional">
        <strong>Optional essay</strong> — excluded from your total score. Write a response if you'd like to practice, then self-grade it against the reference rubric on the Results page.
      </span>
      <span v-else>
        <strong>Scored essay ({{ question.points }} pts)</strong> — counts toward your total score. Write your complete response here, then self-grade it against the official rubric on the Results page.
      </span>
    </p>
    <div class="essay__meta">
      <span class="t-caption t-secondary">
        {{ optional ? 'Optional essay response (self-graded at the end)' : 'Scored essay response (self-graded against rubric at the end)' }}
      </span>
      <span class="t-caption t-secondary">{{ wordCount }} words</span>
    </div>
    <textarea
      :value="answer.text"
      :rows="question.minRows ?? 7"
      :disabled="disabled"
      :placeholder="
        question.placeholder ??
        (optional
          ? 'Write your optional answer and explanation here…'
          : 'Write your full answer and reasoning here…')
      "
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
.essay__notice {
  display: flex;
  align-items: flex-start;
  gap: var(--space-2);
  margin: 0 0 var(--space-1);
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  font-size: 13px;
  line-height: 19px;
  color: var(--text-secondary);
}
.essay__notice--scored {
  border-color: var(--action-primary);
  background: var(--action-primary-subtle);
  color: var(--text-primary);
}
.essay__notice svg {
  flex: none;
  margin-top: 2px;
  color: var(--info);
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
