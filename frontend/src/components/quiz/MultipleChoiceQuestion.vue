<script setup lang="ts">
import { computed } from 'vue'
import type { MultipleChoice } from '@/schemas/question.schema'
import type { McAnswer } from '@/schemas/attempt.schema'
import RichContent from '@/components/content/RichContent.vue'
import MediaViewer from '@/components/content/MediaViewer.vue'

const props = defineProps<{
  question: MultipleChoice
  answer: McAnswer
  optionOrder?: string[]
  disabled?: boolean
}>()

const emit = defineEmits<{ update: [value: McAnswer] }>()

const isMulti = computed(() => props.question.correctOptionIds.length > 1)

const orderedOptions = computed(() => {
  const byId = new Map(props.question.options.map((o) => [o.id, o]))
  if (!props.optionOrder?.length) return props.question.options
  const ordered = props.optionOrder.map((id) => byId.get(id)).filter((o): o is NonNullable<typeof o> => !!o)
  return ordered.length === props.question.options.length ? ordered : props.question.options
})

function isSelected(id: string) {
  return props.answer.optionIds.includes(id)
}

function toggleOption(id: string) {
  if (props.disabled) return
  if (!isMulti.value) {
    emit('update', { optionIds: [id] })
    return
  }
  const current = new Set(props.answer.optionIds)
  if (current.has(id)) current.delete(id)
  else current.add(id)
  emit('update', { optionIds: Array.from(current) })
}

function selectByNumber(index: number) {
  const opt = orderedOptions.value[index]
  if (opt) toggleOption(opt.id)
}

defineExpose({ selectByNumber })
</script>

<template>
  <div class="mc">
    <p v-if="isMulti" class="mc__hint">
      Pilih semua yang benar.
    </p>
    <ul class="mc__list" :role="isMulti ? 'group' : 'radiogroup'" aria-label="Pilihan jawaban">
      <li v-for="(opt, idx) in orderedOptions" :key="opt.id">
        <label
          class="mc__option"
          :class="{ 'mc__option--selected': isSelected(opt.id), 'mc__option--disabled': disabled }"
        >
          <input
            :type="isMulti ? 'checkbox' : 'radio'"
            :name="`mc-${question.id}`"
            :value="opt.id"
            :checked="isSelected(opt.id)"
            :disabled="disabled"
            class="mc__input"
            @change="toggleOption(opt.id)"
          />
          <span class="mc__key" aria-hidden="true">{{ idx + 1 }}</span>
          <span class="mc__content">
            <RichContent :content="opt.text" inline />
            <MediaViewer v-if="opt.media" :media="opt.media" />
          </span>
        </label>
      </li>
    </ul>
  </div>
</template>

<style scoped>
.mc {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}
.mc__hint {
  font-size: 13px;
  line-height: 18px;
  font-weight: 600;
  color: var(--info);
}
.mc__list {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin: 0;
  padding: 0;
  list-style: none;
}
.mc__option {
  display: flex;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  cursor: pointer;
  transition:
    border-color 120ms ease,
    background-color 120ms ease;
}
.mc__option:hover:not(.mc__option--disabled) {
  border-color: var(--action-primary);
  background: var(--bg-page);
}
.mc__option--selected {
  border-color: var(--action-primary);
  background: var(--action-primary-subtle);
}
.mc__option--disabled {
  cursor: not-allowed;
  opacity: 0.7;
}
.mc__input {
  margin-top: 4px;
  width: 18px;
  height: 18px;
  accent-color: var(--action-primary);
  flex: none;
}
.mc__key {
  flex: none;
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
.mc__option--selected .mc__key {
  background: var(--action-primary);
  border-color: var(--action-primary);
  color: var(--text-on-primary);
}
.mc__content {
  flex: 1 1 auto;
  min-width: 0;
  font-size: 15px;
  line-height: 24px;
}
</style>
