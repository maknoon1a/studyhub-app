<script setup lang="ts">
import { computed } from 'vue'
import { AlertCircle } from 'lucide-vue-next'
import type { Blank } from '@/schemas/question.schema'
import type { FigBlankValue } from '@/schemas/attempt.schema'
import { parseUserNumber } from '@/domain/normalization'
import RichContent from '@/components/content/RichContent.vue'

const props = defineProps<{
  questionId: string
  blank: Blank
  value: FigBlankValue | undefined
  compact?: boolean
  disabled?: boolean
}>()

const emit = defineEmits<{ update: [value: FigBlankValue] }>()

const strValue = computed(() => (typeof props.value === 'string' ? props.value : ''))
const arrValue = computed(() => (Array.isArray(props.value) ? props.value : []))

const isInvalidNumber = computed(() => {
  if (props.blank.inputType !== 'number') return false
  if (!strValue.value.trim()) return false
  return !parseUserNumber(strValue.value).valid
})

const isStackedRadio = computed(() => {
  if (props.blank.inputType !== 'radio') return false
  const opts = props.blank.options ?? []
  return opts.length > 4 || opts.some((o) => o.label.length > 26 || o.label.includes('$'))
})

function toggleCheckbox(optId: string) {
  if (props.disabled) return
  const next = new Set(arrValue.value)
  if (next.has(optId)) next.delete(optId)
  else next.add(optId)
  emit('update', Array.from(next))
}
</script>

<template>
  <!-- Number or Text input -->
  <span
    v-if="blank.inputType === 'number' || blank.inputType === 'text'"
    class="blank-wrap"
    :class="{ 'blank-wrap--compact': compact }"
  >
    <span class="blank-input-group">
      <input
        :value="strValue"
        type="text"
        :inputmode="blank.inputType === 'number' ? 'decimal' : 'text'"
        :disabled="disabled"
        :placeholder="blank.inputType === 'number' ? '0' : 'isi…'"
        :aria-label="`Isian ${blank.id}`"
        class="blank-input"
        :class="[
          blank.inputType === 'number' ? 'blank-input--num' : 'blank-input--text',
          { 'blank-input--compact': compact, 'blank-input--error': isInvalidNumber },
        ]"
        @input="emit('update', ($event.target as HTMLInputElement).value)"
      />
      <span v-if="blank.unit" class="blank-unit">{{ blank.unit }}</span>
    </span>
    <span v-if="isInvalidNumber" class="blank-warn" role="alert">
      <AlertCircle :size="13" :stroke-width="2" aria-hidden="true" />
      Bukan angka
    </span>
  </span>

  <!-- Dropdown Select -->
  <span
    v-else-if="blank.inputType === 'select'"
    class="blank-wrap"
    :class="{ 'blank-wrap--compact': compact }"
  >
    <select
      :value="strValue"
      :disabled="disabled"
      :aria-label="`Pilihan ${blank.id}`"
      class="blank-select"
      :class="{ 'blank-select--compact': compact }"
      @change="emit('update', ($event.target as HTMLSelectElement).value)"
    >
      <option value="">— Pilih —</option>
      <option v-for="opt in blank.options ?? []" :key="opt.id" :value="opt.id">
        {{ opt.label }}
      </option>
    </select>
  </span>

  <!-- Stacked Radio (long/LaTeX options) -->
  <div
    v-else-if="blank.inputType === 'radio' && isStackedRadio"
    class="blank-stack"
    role="radiogroup"
    :aria-label="`Pilihan ${blank.id}`"
  >
    <label
      v-for="opt in blank.options ?? []"
      :key="opt.id"
      class="stack-opt"
      :class="{ 'stack-opt--checked': strValue === opt.id }"
    >
      <input
        type="radio"
        :name="`fig-${questionId}-${blank.id}`"
        :value="opt.id"
        :checked="strValue === opt.id"
        :disabled="disabled"
        class="stack-opt__ctrl"
        @change="emit('update', opt.id)"
      />
      <span class="stack-opt__text"><RichContent :content="opt.label" inline /></span>
    </label>
  </div>

  <!-- Inline Pill Radio (short options) -->
  <span
    v-else-if="blank.inputType === 'radio'"
    class="blank-radio-group"
    role="radiogroup"
    :aria-label="`Pilihan ${blank.id}`"
  >
    <label
      v-for="opt in blank.options ?? []"
      :key="opt.id"
      class="blank-radio"
      :class="{ 'blank-radio--checked': strValue === opt.id }"
    >
      <input
        type="radio"
        :name="`fig-${questionId}-${blank.id}`"
        :value="opt.id"
        :checked="strValue === opt.id"
        :disabled="disabled"
        class="visually-hidden"
        @change="emit('update', opt.id)"
      />
      <RichContent :content="opt.label" inline />
    </label>
  </span>

  <!-- Multi-select Checkbox group -->
  <div
    v-else-if="blank.inputType === 'checkbox'"
    class="blank-stack"
    role="group"
    :aria-label="`Pilihan jamak ${blank.id}`"
  >
    <p class="stack-hint">Pilih semua yang benar.</p>
    <label
      v-for="opt in blank.options ?? []"
      :key="opt.id"
      class="stack-opt"
      :class="{ 'stack-opt--checked': arrValue.includes(opt.id) }"
    >
      <input
        type="checkbox"
        :value="opt.id"
        :checked="arrValue.includes(opt.id)"
        :disabled="disabled"
        class="stack-opt__ctrl"
        @change="toggleCheckbox(opt.id)"
      />
      <span class="stack-opt__text"><RichContent :content="opt.label" inline /></span>
    </label>
  </div>
</template>

<style scoped>
.blank-wrap {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  vertical-align: middle;
  gap: 4px;
  margin: 2px 3px;
  max-width: 100%;
}
.blank-wrap--compact {
  margin: 0;
}
.blank-input-group {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  max-width: 100%;
}
.blank-input {
  height: 34px;
  padding: 0 var(--space-2);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  font-size: 14px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--text-primary);
}
.blank-input--num {
  width: 96px;
  text-align: center;
}
.blank-input--text {
  width: 168px;
  max-width: 100%;
}
.blank-input--compact.blank-input--num {
  width: 78px;
  height: 30px;
  font-size: 13px;
}
.blank-input--compact.blank-input--text {
  width: 112px;
  height: 30px;
  font-size: 13px;
}
.blank-input:focus {
  outline: none;
  border: 2px solid var(--action-primary);
}
.blank-input--error {
  border: 2px solid var(--error);
  background: var(--error-subtle);
}
.blank-unit {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-secondary);
}
.blank-warn {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 1px 6px;
  border-radius: var(--radius-sm);
  background: var(--error-subtle);
  color: var(--error);
  font-size: 11px;
  line-height: 16px;
  font-weight: 600;
}
.blank-select {
  height: 34px;
  max-width: 100%;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}
.blank-select--compact {
  height: 30px;
  padding: 0 var(--space-2);
  font-size: 13px;
}
.blank-select:focus {
  outline: none;
  border: 2px solid var(--action-primary);
}
.blank-radio-group {
  display: inline-flex;
  flex-wrap: wrap;
  align-items: center;
  vertical-align: middle;
  gap: 6px;
  margin: 3px 4px;
  max-width: 100%;
}
.blank-radio {
  display: inline-flex;
  align-items: center;
  min-height: 32px;
  padding: 2px 10px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-full);
  background: var(--bg-surface);
  font-size: 13px;
  line-height: 18px;
  font-weight: 600;
  color: var(--text-secondary);
  cursor: pointer;
}
.blank-radio:hover {
  border-color: var(--action-primary);
  color: var(--action-primary);
}
.blank-radio--checked {
  border-color: var(--action-primary);
  background: var(--action-primary-subtle);
  color: var(--text-on-primary-subtle);
}
.blank-stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin: var(--space-2) 0;
  width: 100%;
}
.stack-hint {
  margin: 0;
  font-size: 12px;
  font-weight: 600;
  color: var(--info);
}
.stack-opt {
  display: flex;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-2) var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  cursor: pointer;
  line-height: 22px;
  font-size: 14px;
}
.stack-opt:hover {
  border-color: var(--action-primary);
  background: var(--bg-page);
}
.stack-opt--checked {
  border-color: var(--action-primary);
  background: var(--action-primary-subtle);
}
.stack-opt__ctrl {
  margin-top: 3px;
  width: 17px;
  height: 17px;
  accent-color: var(--action-primary);
  flex: none;
}
.stack-opt__text {
  flex: 1 1 auto;
  min-width: 0;
}
@media (max-width: 640px) {
  .blank-input--num {
    width: 82px;
  }
  .blank-input--text {
    width: 144px;
  }
}
</style>
