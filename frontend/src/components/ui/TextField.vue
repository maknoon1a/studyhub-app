<script setup lang="ts">
import { computed, ref, useId, type Component } from 'vue'
import { CircleX, Eye, EyeOff } from 'lucide-vue-next'

const props = withDefaults(
  defineProps<{
    label: string
    type?: 'text' | 'password' | 'email' | 'number' | 'tel' | 'date' | 'month' | 'search'
    helper?: string
    error?: string
    optional?: boolean
    disabled?: boolean
    readonly?: boolean
    required?: boolean
    placeholder?: string
    autocomplete?: string
    inputmode?: 'text' | 'numeric' | 'decimal' | 'email' | 'tel' | 'search'
    maxlength?: number
    min?: string | number
    max?: string | number
    leftIcon?: Component
    hideLabel?: boolean
  }>(),
  { type: 'text' },
)

const model = defineModel<string | number | null>({ default: '' })
const inputRef = ref<HTMLInputElement | null>(null)

const id = useId()
const helperId = `${id}-helper`
const showPassword = ref(false)

const inputType = computed(() =>
  props.type === 'password' && showPassword.value ? 'text' : props.type,
)
const describedBy = computed(() => (props.error || props.helper ? helperId : undefined))

defineExpose({ focus: () => inputRef.value?.focus() })
</script>

<template>
  <div class="field" :class="{ 'field--error': !!error, 'field--disabled': disabled }">
    <label :for="id" class="field__label" :class="{ 'visually-hidden': hideLabel }">
      {{ label }}<span v-if="optional" class="field__optional"> (opsional)</span>
    </label>
    <div class="field__control" :class="{ 'field__control--readonly': readonly }">
      <component
        :is="leftIcon"
        v-if="leftIcon"
        class="field__icon"
        :size="20"
        :stroke-width="1.75"
        aria-hidden="true"
      />
      <input
        :id="id"
        ref="inputRef"
        v-model="model"
        class="field__input"
        :type="inputType"
        :disabled="disabled"
        :readonly="readonly"
        :required="required"
        :placeholder="placeholder"
        :autocomplete="autocomplete"
        :inputmode="inputmode"
        :maxlength="maxlength"
        :min="min"
        :max="max"
        :aria-invalid="error ? 'true' : undefined"
        :aria-describedby="describedBy"
      />
      <button
        v-if="type === 'password'"
        type="button"
        class="field__toggle"
        :aria-label="showPassword ? 'Sembunyikan password' : 'Tampilkan password'"
        :aria-pressed="showPassword"
        :disabled="disabled"
        @click="showPassword = !showPassword"
      >
        <EyeOff v-if="showPassword" :size="20" :stroke-width="1.75" aria-hidden="true" />
        <Eye v-else :size="20" :stroke-width="1.75" aria-hidden="true" />
      </button>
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
  color: var(--text-primary);
}
.field__optional {
  font-weight: 400;
  color: var(--text-secondary);
}
.field__control {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  height: var(--size-control-md);
  padding: 0 var(--space-4);
  background: var(--bg-surface);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-md);
  transition: border-color 120ms ease;
}
.field__control:hover {
  border-color: var(--text-primary);
}
.field__control:focus-within {
  border: 2px solid var(--action-primary);
  padding: 0 calc(var(--space-4) - 1px);
}
.field--error .field__control {
  border: 2px solid var(--error);
  padding: 0 calc(var(--space-4) - 1px);
}
.field--disabled .field__control {
  background: var(--bg-sunken);
  border-color: var(--border-default);
}
.field__control--readonly {
  background: var(--bg-sunken);
  border-color: transparent;
}
.field__icon {
  flex: none;
  color: var(--text-secondary);
}
.field__input {
  flex: 1 1 auto;
  min-width: 0;
  height: 100%;
  border: 0;
  background: transparent;
  font-size: 16px;
  line-height: 24px;
  color: var(--text-primary);
  outline: none;
}
.field__input::placeholder {
  color: var(--text-tertiary);
}
.field__input:disabled {
  color: var(--text-disabled);
}
.field__toggle {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 44px;
  height: 44px;
  margin-right: calc(var(--space-3) * -1);
  border: 0;
  border-radius: var(--radius-md);
  background: transparent;
  color: var(--text-secondary);
}
.field__toggle:hover:not(:disabled) {
  color: var(--text-primary);
  background: var(--bg-sunken);
}
.field__toggle:focus-visible {
  outline: 2px solid var(--focus-ring);
  outline-offset: -2px;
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
