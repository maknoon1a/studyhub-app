<script setup lang="ts">
import { computed, ref, useId } from 'vue'
import { CircleX } from 'lucide-vue-next'

const props = withDefaults(
  defineProps<{
    label: string
    helper?: string
    error?: string
    optional?: boolean
    disabled?: boolean
    required?: boolean
    placeholder?: string
    rows?: number
    maxlength?: number
  }>(),
  { rows: 3 },
)

const model = defineModel<string>({ default: '' })
const id = useId()
const helperId = `${id}-helper`
const describedBy = computed(() => (props.error || props.helper ? helperId : undefined))
const el = ref<HTMLTextAreaElement | null>(null)
defineExpose({ focus: () => el.value?.focus() })
</script>

<template>
  <div class="field" :class="{ 'field--error': !!error }">
    <label :for="id" class="field__label">
      {{ label }}<span v-if="optional" class="field__optional"> (opsional)</span>
    </label>
    <textarea
      :id="id"
      ref="el"
      v-model="model"
      class="field__textarea"
      :rows="rows"
      :disabled="disabled"
      :required="required"
      :placeholder="placeholder"
      :maxlength="maxlength"
      :aria-invalid="error ? 'true' : undefined"
      :aria-describedby="describedBy"
    />
    <p v-if="error" :id="helperId" class="field__helper field__helper--error">
      <CircleX :size="16" :stroke-width="1.75" aria-hidden="true" />
      <span>{{ error }}</span>
    </p>
    <p v-else-if="helper" :id="helperId" class="field__helper">{{ helper }}</p>
  </div>
</template>

<style scoped>
.field {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  min-width: 0;
}
.field__label {
  font-size: 14px;
  line-height: 20px;
  font-weight: 600;
}
.field__optional {
  font-weight: 400;
  color: var(--text-secondary);
}
.field__textarea {
  width: 100%;
  min-height: 72px;
  padding: var(--space-3) var(--space-4);
  background: var(--bg-surface);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-md);
  font-size: 16px;
  line-height: 24px;
  color: var(--text-primary);
  resize: vertical;
}
.field__textarea::placeholder {
  color: var(--text-tertiary);
}
.field__textarea:hover:not(:disabled) {
  border-color: var(--text-primary);
}
.field__textarea:focus-visible {
  outline: none;
  border: 2px solid var(--action-primary);
  padding: calc(var(--space-3) - 1px) calc(var(--space-4) - 1px);
}
.field--error .field__textarea {
  border: 2px solid var(--error);
  padding: calc(var(--space-3) - 1px) calc(var(--space-4) - 1px);
}
.field__textarea:disabled {
  background: var(--bg-sunken);
  border-color: var(--border-default);
  color: var(--text-disabled);
}
.field__helper {
  font-size: 14px;
  line-height: 20px;
  color: var(--text-secondary);
}
.field__helper--error {
  display: flex;
  align-items: flex-start;
  gap: var(--space-1);
  color: var(--error);
}
.field__helper--error svg {
  flex: none;
  margin-top: 2px;
}
</style>
