<script setup lang="ts">
import { computed } from 'vue'
import { RotateCcw } from 'lucide-vue-next'
import type { Blank, FillInGroup } from '@/schemas/question.schema'
import type { FigAnswer, FigBlankValue } from '@/schemas/attempt.schema'
import { isBlankFilled } from '@/domain/grading'
import { parseFillInTemplate } from '@/domain/templateParser'
import RichContent from '@/components/content/RichContent.vue'
import FillInBlankInput from './FillInBlankInput.vue'

const props = defineProps<{
  question: FillInGroup
  answer: FigAnswer
  disabled?: boolean
}>()

const emit = defineEmits<{ update: [value: FigAnswer] }>()

const blankMap = computed(() => new Map<string, Blank>(props.question.blanks.map((b) => [b.id, b])))
const parsedBlocks = computed(() => parseFillInTemplate(props.question.template))

const filledCount = computed(
  () => props.question.blanks.filter((b) => isBlankFilled(props.answer.blanks[b.id])).length,
)

function setBlank(blankId: string, value: FigBlankValue) {
  if (props.disabled) return
  emit('update', {
    blanks: { ...props.answer.blanks, [blankId]: value },
  })
}

function resetBlanks() {
  if (props.disabled || filledCount.value === 0) return
  emit('update', { blanks: {} })
}
</script>

<template>
  <div class="fig">
    <div class="fig__meta">
      <span class="t-caption t-secondary">
        {{ filledCount }}/{{ question.blanks.length }} filled
      </span>
      <button
        v-if="!disabled && filledCount > 0"
        type="button"
        class="fig__reset"
        @click="resetBlanks"
      >
        <RotateCcw :size="13" :stroke-width="2" aria-hidden="true" />
        Reset Blanks
      </button>
    </div>

    <div class="fig__body">
      <template v-for="(block, bIdx) in parsedBlocks" :key="bIdx">
        <div v-if="block.kind === 'spacer'" class="fig__spacer" />

        <h4 v-else-if="block.kind === 'heading'" class="fig__heading">
          <template v-for="(seg, si) in block.segments" :key="si">
            <RichContent v-if="seg.kind === 'text'" :content="seg.text" inline />
          </template>
        </h4>

        <div v-else-if="block.kind === 'table'" class="fig__table-wrap">
          <table class="fig__table">
            <thead v-if="block.headers.length">
              <tr>
                <th v-for="(cell, ci) in block.headers" :key="ci">
                  <template v-for="(seg, si) in cell" :key="si">
                    <RichContent v-if="seg.kind === 'text'" :content="seg.text" inline />
                  </template>
                </th>
              </tr>
            </thead>
            <tbody>
              <tr v-for="(row, ri) in block.rows" :key="ri">
                <td v-for="(cell, ci) in row" :key="ci">
                  <div class="fig__cell">
                    <template v-for="(seg, si) in cell" :key="si">
                      <RichContent v-if="seg.kind === 'text'" :content="seg.text" inline />
                      <FillInBlankInput
                        v-else-if="blankMap.get(seg.blankId)"
                        :question-id="question.id"
                        :blank="blankMap.get(seg.blankId)!"
                        :value="answer.blanks[seg.blankId]"
                        :disabled="disabled"
                        compact
                        @update="setBlank(seg.blankId, $event)"
                      />
                    </template>
                  </div>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div v-else :class="block.kind === 'bullet' ? 'fig__bullet' : 'fig__paragraph'">
          <span v-if="block.kind === 'bullet'" class="fig__dot" aria-hidden="true">{{ block.marker }}</span>
          <div class="fig__flow">
            <template v-for="(seg, si) in block.segments" :key="si">
              <RichContent v-if="seg.kind === 'text'" :content="seg.text" inline />
              <FillInBlankInput
                v-else-if="blankMap.get(seg.blankId)"
                :question-id="question.id"
                :blank="blankMap.get(seg.blankId)!"
                :value="answer.blanks[seg.blankId]"
                :disabled="disabled"
                @update="setBlank(seg.blankId, $event)"
              />
            </template>
          </div>
        </div>
      </template>
    </div>
  </div>
</template>

<style scoped>
.fig {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  min-width: 0;
  max-width: 100%;
}
.fig__meta {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2);
  padding: var(--space-2) var(--space-3);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.fig__reset {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 3px 10px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
  cursor: pointer;
}
.fig__reset:hover {
  border-color: var(--error);
  color: var(--error);
  background: var(--error-subtle);
}
.fig__body {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  font-size: 15px;
  line-height: 28px;
  min-width: 0;
  max-width: 100%;
}
.fig__spacer {
  height: var(--space-2);
}
.fig__heading {
  margin: var(--space-2) 0 0;
  font-size: 15px;
  line-height: 22px;
  font-weight: 700;
  color: var(--action-primary);
}
.fig__bullet {
  display: flex;
  align-items: flex-start;
  gap: var(--space-2);
  padding-left: var(--space-2);
}
.fig__dot {
  flex: none;
  color: var(--text-tertiary);
  line-height: 36px;
}
.fig__paragraph {
  display: block;
}
.fig__flow {
  flex: 1 1 auto;
  min-width: 0;
  display: block;
  line-height: 36px;
  overflow-wrap: break-word;
}
.fig__table-wrap {
  display: block;
  width: 100%;
  max-width: 100%;
  min-width: 0;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  margin: var(--space-1) 0;
}
.fig__table {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
  line-height: 20px;
}
.fig__table th,
.fig__table td {
  padding: var(--space-2) var(--space-3);
  border-top: 1px solid var(--divider);
  border-left: 1px solid var(--divider);
  text-align: center;
  vertical-align: middle;
}
.fig__table th:first-child,
.fig__table td:first-child {
  border-left: 0;
  text-align: left;
  font-weight: 600;
}
.fig__table thead th {
  border-top: 0;
  background: var(--bg-page);
  font-weight: 600;
  color: var(--text-secondary);
  white-space: nowrap;
}
.fig__cell {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  flex-wrap: wrap;
  gap: 4px;
}
</style>
