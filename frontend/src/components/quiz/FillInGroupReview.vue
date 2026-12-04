<script setup lang="ts">
import { computed, ref } from 'vue'
import { Check, ChevronDown, ChevronUp, X } from 'lucide-vue-next'
import type { Blank, FillInGroup } from '@/schemas/question.schema'
import type { FigAnswer } from '@/schemas/attempt.schema'
import { formatExpectedBlankAnswer, formatUserBlankAnswer, gradeBlank } from '@/domain/grading'
import { parseFillInTemplate } from '@/domain/templateParser'
import RichContent from '@/components/content/RichContent.vue'

const props = defineProps<{
  question: FillInGroup
  answer: FigAnswer
}>()

const showTable = ref(false)

const blankMap = computed(() => new Map<string, Blank>(props.question.blanks.map((b) => [b.id, b])))
const parsedBlocks = computed(() => parseFillInTemplate(props.question.template))

const blankRows = computed(() =>
  props.question.blanks.map((blank, idx) => {
    const raw = props.answer.blanks[blank.id]
    const res = gradeBlank(blank, raw)
    const userDisplay = formatUserBlankAnswer(blank, raw)
    const expectedDisplay = formatExpectedBlankAnswer(blank)
    return {
      index: idx + 1,
      blank,
      raw,
      userDisplay,
      expectedDisplay,
      ...res,
    }
  }),
)

const rowById = computed(() => new Map(blankRows.value.map((r) => [r.blank.id, r])))
const correctCount = computed(() => blankRows.value.filter((r) => r.correct).length)
</script>

<template>
  <div class="fig-rev">
    <div class="fig-rev__bar">
      <span class="t-body-sm">
        <strong>{{ correctCount }}</strong> of <strong>{{ question.blanks.length }}</strong> blanks correct
      </span>
      <button type="button" class="fig-rev__toggle" @click="showTable = !showTable">
        <span>{{ showTable ? 'Hide breakdown table' : 'View breakdown table' }}</span>
        <ChevronUp v-if="showTable" :size="15" :stroke-width="2" />
        <ChevronDown v-else :size="15" :stroke-width="2" />
      </button>
    </div>

    <div class="fig-rev__body">
      <template v-for="(block, bIdx) in parsedBlocks" :key="bIdx">
        <div v-if="block.kind === 'spacer'" class="fig-rev__spacer" />

        <h4 v-else-if="block.kind === 'heading'" class="fig-rev__heading">
          <template v-for="(seg, si) in block.segments" :key="si">
            <RichContent v-if="seg.kind === 'text'" :content="seg.text" inline />
          </template>
        </h4>

        <div v-else-if="block.kind === 'table'" class="fig-rev__table-wrap">
          <table class="fig-rev__data-table">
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
                  <template v-for="(seg, si) in cell" :key="si">
                    <RichContent v-if="seg.kind === 'text'" :content="seg.text" inline />
                    <span
                      v-else-if="blankMap.has(seg.blankId) && rowById.get(seg.blankId)"
                      class="pill"
                      :class="rowById.get(seg.blankId)!.correct ? 'pill--ok' : 'pill--bad'"
                    >
                      <Check
                        v-if="rowById.get(seg.blankId)!.correct"
                        :size="12"
                        :stroke-width="2.5"
                        aria-hidden="true"
                      />
                      <X v-else :size="12" :stroke-width="2.5" aria-hidden="true" />
                      <span class="pill__user"><RichContent :content="rowById.get(seg.blankId)!.userDisplay" inline /></span>
                      <span v-if="!rowById.get(seg.blankId)!.correct" class="pill__key">
                        → <RichContent :content="rowById.get(seg.blankId)!.expectedDisplay" inline />
                      </span>
                    </span>
                  </template>
                </td>
              </tr>
            </tbody>
          </table>
        </div>

        <div v-else :class="block.kind === 'bullet' ? 'fig-rev__bullet' : 'fig-rev__paragraph'">
          <span v-if="block.kind === 'bullet'" class="fig-rev__dot" aria-hidden="true">
            {{ block.marker }}
          </span>
          <div class="fig-rev__flow">
            <template v-for="(seg, si) in block.segments" :key="si">
              <RichContent v-if="seg.kind === 'text'" :content="seg.text" inline />
              <span
                v-else-if="blankMap.has(seg.blankId) && rowById.get(seg.blankId)"
                class="pill"
                :class="rowById.get(seg.blankId)!.correct ? 'pill--ok' : 'pill--bad'"
              >
                <Check
                  v-if="rowById.get(seg.blankId)!.correct"
                  :size="13"
                  :stroke-width="2.5"
                  aria-hidden="true"
                />
                <X v-else :size="13" :stroke-width="2.5" aria-hidden="true" />
                <span class="pill__user"><RichContent :content="rowById.get(seg.blankId)!.userDisplay" inline /></span>
                <span v-if="!rowById.get(seg.blankId)!.correct" class="pill__key">
                  → <RichContent :content="rowById.get(seg.blankId)!.expectedDisplay" inline />
                </span>
              </span>
            </template>
          </div>
        </div>
      </template>
    </div>

    <div v-if="showTable" class="fig-rev__table-wrap">
      <table class="fig-rev__table">
        <thead>
          <tr>
            <th>#</th>
            <th>Blank ID</th>
            <th>Your Answer</th>
            <th>Answer Key</th>
            <th>Status</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="row in blankRows" :key="row.blank.id">
            <td class="num">{{ row.index }}</td>
            <td><code>{{ row.blank.id }}</code></td>
            <td><RichContent :content="row.userDisplay" inline /></td>
            <td><strong><RichContent :content="row.expectedDisplay" inline /></strong></td>
            <td>
              <span class="status-tag" :class="row.correct ? 'status-tag--ok' : 'status-tag--bad'">
                {{ row.correct ? 'Correct' : row.ratio > 0 ? 'Partial' : row.answered ? 'Incorrect' : 'Empty' }}
              </span>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>

<style scoped>
.fig-rev {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  min-width: 0;
  max-width: 100%;
}
.fig-rev__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2);
  padding: var(--space-2) var(--space-3);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.fig-rev__toggle {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 4px var(--space-2);
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  font-size: 13px;
  font-weight: 600;
  color: var(--action-primary);
}
.fig-rev__toggle:hover {
  background: var(--action-primary-subtle);
}
.fig-rev__body {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  font-size: 15px;
  min-width: 0;
  max-width: 100%;
}
.fig-rev__spacer {
  height: var(--space-1);
}
.fig-rev__heading {
  margin: var(--space-2) 0 0;
  font-size: 15px;
  line-height: 22px;
  font-weight: 700;
  color: var(--action-primary);
}
.fig-rev__bullet {
  display: flex;
  align-items: flex-start;
  gap: var(--space-2);
  padding-left: var(--space-2);
}
.fig-rev__dot {
  flex: none;
  color: var(--text-tertiary);
  line-height: 32px;
}
.fig-rev__flow {
  flex: 1 1 auto;
  min-width: 0;
  display: block;
  line-height: 32px;
  overflow-wrap: break-word;
}
.pill {
  display: inline-flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 4px;
  vertical-align: middle;
  margin: 2px 3px;
  padding: 1px 8px;
  border-radius: var(--radius-sm);
  font-size: 13px;
  line-height: 22px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  max-width: 100%;
}
.pill--ok {
  background: var(--success-subtle);
  border: 1px solid var(--success);
  color: var(--success);
}
.pill--bad {
  background: var(--error-subtle);
  border: 1px solid var(--error);
  color: var(--error);
}
.pill__key {
  padding-left: 4px;
  color: var(--text-primary);
  font-weight: 700;
}
.fig-rev__table-wrap {
  display: block;
  width: 100%;
  max-width: 100%;
  min-width: 0;
  overflow-x: auto;
  -webkit-overflow-scrolling: touch;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
}
.fig-rev__table,
.fig-rev__data-table {
  width: 100%;
  border-collapse: collapse;
  font-size: 13px;
  line-height: 20px;
}
.fig-rev__table th,
.fig-rev__table td,
.fig-rev__data-table th,
.fig-rev__data-table td {
  padding: var(--space-2) var(--space-3);
  border-top: 1px solid var(--divider);
  text-align: left;
}
.fig-rev__data-table th,
.fig-rev__data-table td {
  border-left: 1px solid var(--divider);
  text-align: center;
}
.fig-rev__data-table th:first-child,
.fig-rev__data-table td:first-child {
  border-left: 0;
  text-align: left;
  font-weight: 600;
}
.fig-rev__table th,
.fig-rev__data-table th {
  border-top: 0;
  background: var(--bg-page);
  font-weight: 600;
  color: var(--text-secondary);
}
.fig-rev__table .num {
  font-variant-numeric: tabular-nums;
  color: var(--text-secondary);
}
.status-tag {
  display: inline-block;
  padding: 1px 8px;
  border-radius: var(--radius-full);
  font-size: 12px;
  font-weight: 600;
}
.status-tag--ok {
  background: var(--success-subtle);
  color: var(--success);
}
.status-tag--bad {
  background: var(--error-subtle);
  color: var(--error);
}
</style>
