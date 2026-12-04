<script setup lang="ts">
import { computed } from 'vue'
import type { TrueFalse } from '@/schemas/question.schema'
import type { TfAnswer } from '@/schemas/attempt.schema'
import TextareaField from '@/components/ui/TextareaField.vue'

const props = defineProps<{
  question: TrueFalse
  answer: TfAnswer
  showValidation?: boolean
  disabled?: boolean
}>()

const emit = defineEmits<{ update: [value: TfAnswer] }>()

const reasonError = computed(() => {
  if (props.answer.value !== false) return ''
  if (props.answer.reason.trim()) return ''
  return 'A reason is required when selecting False.'
})

function choose(val: boolean) {
  if (props.disabled) return
  emit('update', { value: val, reason: props.answer.reason })
}

function onReasonInput(reason: string) {
  emit('update', { value: props.answer.value, reason })
}

function selectByNumber(index: number) {
  if (index === 0) choose(true)
  else if (index === 1) choose(false)
}

defineExpose({ selectByNumber })
</script>

<template>
  <div class="tf">
    <div class="tf__choices" role="radiogroup" aria-label="Select True or False">
      <label class="tf__card" :class="{ 'tf__card--selected': answer.value === true }">
        <input
          type="radio"
          :name="`tf-${question.id}`"
          :checked="answer.value === true"
          :disabled="disabled"
          class="tf__input"
          @change="choose(true)"
        />
        <span class="tf__key" aria-hidden="true">1</span>
        <span class="tf__label">True</span>
      </label>

      <label class="tf__card" :class="{ 'tf__card--selected': answer.value === false }">
        <input
          type="radio"
          :name="`tf-${question.id}`"
          :checked="answer.value === false"
          :disabled="disabled"
          class="tf__input"
          @change="choose(false)"
        />
        <span class="tf__key" aria-hidden="true">2</span>
        <span class="tf__label">False</span>
      </label>
    </div>

    <div v-if="answer.value === false" class="tf__reason">
      <TextareaField
        :model-value="answer.reason"
        label="Reason"
        placeholder="Explain why this statement is false…"
        :rows="3"
        :required="true"
        :disabled="disabled"
        :error="showValidation && !answer.reason.trim() ? reasonError : undefined"
        @update:model-value="onReasonInput"
      />
    </div>
  </div>
</template>

<style scoped>
.tf {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
.tf__choices {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-3);
}
.tf__card {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-height: 54px;
  padding: var(--space-3) var(--space-4);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  cursor: pointer;
  transition:
    border-color 120ms ease,
    background-color 120ms ease;
}
.tf__card:hover {
  border-color: var(--action-primary);
  background: var(--bg-page);
}
.tf__card--selected {
  border-color: var(--action-primary);
  background: var(--action-primary-subtle);
}
.tf__input {
  width: 18px;
  height: 18px;
  accent-color: var(--action-primary);
}
.tf__key {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border-radius: var(--radius-sm);
  background: var(--bg-page);
  border: 1px solid var(--border-default);
  font-size: 12px;
  font-weight: 700;
  color: var(--text-secondary);
}
.tf__card--selected .tf__key {
  background: var(--action-primary);
  border-color: var(--action-primary);
  color: var(--text-on-primary);
}
.tf__label {
  font-size: 16px;
  font-weight: 600;
}
.tf__reason {
  padding: var(--space-4);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
@media (max-width: 480px) {
  .tf__choices {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
