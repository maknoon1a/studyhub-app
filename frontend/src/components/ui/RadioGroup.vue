<script setup lang="ts">
import { useId } from 'vue'

defineProps<{
  label: string
  options: { value: string; label: string }[]
  disabled?: boolean
}>()
const model = defineModel<string>({ required: true })
const name = useId()
</script>

<template>
  <fieldset class="radio-group" :disabled="disabled">
    <legend class="radio-group__legend">{{ label }}</legend>
    <div class="radio-group__options">
      <label v-for="opt in options" :key="opt.value" class="radio">
        <input v-model="model" type="radio" :name="name" :value="opt.value" class="radio__input" />
        <span class="radio__dot" aria-hidden="true" />
        <span>{{ opt.label }}</span>
      </label>
    </div>
  </fieldset>
</template>

<style scoped>
.radio-group {
  margin: 0;
  padding: 0;
  border: 0;
  min-width: 0;
}
.radio-group__legend {
  padding: 0;
  margin-bottom: var(--space-2);
  font-size: 14px;
  line-height: 20px;
  font-weight: 600;
}
.radio-group__options {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2) var(--space-6);
}
.radio {
  position: relative;
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  min-height: 44px;
  font-size: 16px;
  line-height: 24px;
  cursor: pointer;
}
.radio__input {
  position: absolute;
  opacity: 0;
  width: 1px;
  height: 1px;
}
.radio__dot {
  flex: none;
  width: 20px;
  height: 20px;
  border: 2px solid var(--border-strong);
  border-radius: var(--radius-full);
  background: var(--bg-surface);
}
.radio:hover .radio__dot {
  border-color: var(--text-primary);
}
.radio__input:checked + .radio__dot {
  border-color: var(--action-primary);
  background: radial-gradient(circle, var(--action-primary) 0 4px, var(--bg-surface) 5px);
}
.radio__input:focus-visible + .radio__dot {
  outline: 2px solid var(--focus-ring);
  outline-offset: 2px;
}
.radio-group:disabled .radio {
  color: var(--text-disabled);
  cursor: not-allowed;
}
.radio-group:disabled .radio__dot {
  border-color: var(--border-default);
  background: var(--bg-sunken);
}
</style>
