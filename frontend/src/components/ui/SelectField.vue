<script setup lang="ts">
import { computed, useId } from 'vue'
import { ChevronDown, CircleX } from 'lucide-vue-next'

export interface SelectOption {
  value: string
  label: string
  disabled?: boolean
}

const props = defineProps<{
  label: string
  options: SelectOption[]
  placeholder?: string
  helper?: string
  error?: string
  optional?: boolean
  disabled?: boolean
  required?: boolean
}>()

const model = defineModel<string>({ default: '' })
const id = useId()
const helperId = `${id}-helper`
const describedBy = computed(() => (props.error || props.helper ? helperId : undefined))
</script>

<template>
  <div class="field" :class="{ 'field--error': !!error, 'field--disabled': disabled }">
    <label :for="id" class="field__label">
      {{ label }}<span v-if="optional" class="field__optional"> (opsional)</span>
    </label>
    <div class="field__control">
      <select
        :id="id"
        v-model="model"
        class="field__select"
        :disabled="disabled"
        :required="required"
        :aria-invalid="error ? 'true' : undefined"
        :aria-describedby="describedBy"
      >
        <option v-if="placeholder !== undefined" value="">{{ placeholder }}</option>
        <option v-for="opt in options" :key="opt.value" :value="opt.value" :disabled="opt.disabled">
          {{ opt.label }}
        </option>
      </select>
      <ChevronDown class="field__chevron" :size="20" :stroke-width="1.75" aria-hidden="true" />
    </div>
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
.field__control {
  position: relative;
  min-width: 0;
}
.field__select {
  -webkit-appearance: none;
  -moz-appearance: none;
  appearance: none;
  background-image: none;
  display: block;
  width: 100%;
  min-width: 0;
  height: var(--size-control-md);
  padding: 0 calc(var(--space-4) + 28px) 0 var(--space-4);
  background: var(--bg-surface);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-md);
  font-size: 16px;
  line-height: 24px;
  color: var(--text-primary);
  white-space: nowrap;
  overflow: hidden;
  text-overflow: ellipsis;
}
.field__select::picker-icon {
  display: none;
}
.field__select:hover:not(:disabled) {
  border-color: var(--text-primary);
}
.field__select:focus-visible {
  outline: none;
  border: 2px solid var(--action-primary);
  padding-left: calc(var(--space-4) - 1px);
}
.field--error .field__select {
  border: 2px solid var(--error);
  padding-left: calc(var(--space-4) - 1px);
}
.field__select:disabled {
  background: var(--bg-sunken);
  border-color: var(--border-default);
  color: var(--text-disabled);
}
.field__chevron {
  position: absolute;
  right: var(--space-4);
  top: 50%;
  transform: translateY(-50%);
  color: var(--text-secondary);
  pointer-events: none;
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
