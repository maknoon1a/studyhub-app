<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { BookOpen, Calculator, Copy, Delete, NotebookPen, X } from 'lucide-vue-next'
import { evaluateExpression } from '@/domain/calculator'
import { useToast } from '@/composables/useToast'
import RichContent from '@/components/content/RichContent.vue'

export type DrawerToolTab = 'scratchpad' | 'calculator' | 'cheatsheet'

const props = defineProps<{
  open: boolean
  activeTab: DrawerToolTab
  questionNumber: number
  scratchpadText: string
  showCalculator: boolean
  cheatSheet: string | null
}>()

const emit = defineEmits<{
  close: []
  'update:activeTab': [tab: DrawerToolTab]
  'update:scratchpadText': [text: string]
}>()

const toast = useToast()

// Scientific calculator state
const expr = ref('')
const angleUnit = ref<'rad' | 'deg'>('rad')
const calcResult = ref('')
const calcError = ref('')
const history = ref<{ expr: string; result: string }[]>([])

const availableTabs = computed<{ id: DrawerToolTab; label: string; icon: typeof NotebookPen }[]>(() => {
  const list: { id: DrawerToolTab; label: string; icon: typeof NotebookPen }[] = [
    { id: 'scratchpad', label: 'Scratchpad', icon: NotebookPen },
  ]
  if (props.showCalculator) list.push({ id: 'calculator', label: 'Calculator', icon: Calculator })
  if (props.cheatSheet) list.push({ id: 'cheatsheet', label: 'Formulas', icon: BookOpen })
  return list
})

watch(
  () => [props.activeTab, availableTabs.value.length],
  () => {
    if (!availableTabs.value.some((t) => t.id === props.activeTab)) {
      emit('update:activeTab', 'scratchpad')
    }
  },
)

function appendToken(token: string) {
  expr.value += token
  calcError.value = ''
}

function backspace() {
  expr.value = expr.value.slice(0, -1)
  calcError.value = ''
}

function clearCalc() {
  expr.value = ''
  calcResult.value = ''
  calcError.value = ''
}

function runCalc() {
  calcError.value = ''
  if (!expr.value.trim()) return
  try {
    const val = evaluateExpression(expr.value, angleUnit.value)
    const formatted = Number(val.toPrecision(10)).toString()
    calcResult.value = formatted
    history.value = [{ expr: expr.value, result: formatted }, ...history.value.slice(0, 9)]
  } catch (e) {
    calcError.value = e instanceof Error ? e.message : 'Invalid expression'
  }
}

async function copyValue(value: string) {
  try {
    await navigator.clipboard.writeText(value)
    toast.success(`Copied: ${value}`)
  } catch {
    toast.error('Failed to copy to clipboard.')
  }
}

const FUNC_KEYS = [
  { label: 'sin', insert: 'sin(' },
  { label: 'cos', insert: 'cos(' },
  { label: 'tan', insert: 'tan(' },
  { label: 'ln', insert: 'ln(' },
  { label: 'log', insert: 'log(' },
  { label: 'exp', insert: 'exp(' },
  { label: '√', insert: 'sqrt(' },
  { label: 'x^y', insert: '^' },
  { label: '(', insert: '(' },
  { label: ')', insert: ')' },
  { label: 'π', insert: 'pi' },
  { label: 'e', insert: 'e' },
]

const NUM_KEYS = [
  '7', '8', '9', '/',
  '4', '5', '6', '*',
  '1', '2', '3', '-',
  '0', '.', 'ANS', '+',
]

function onNumKey(key: string) {
  if (key === 'ANS') {
    if (calcResult.value) appendToken(calcResult.value)
    return
  }
  appendToken(key)
}
</script>

<template>
  <div v-if="open" class="drawer-backdrop" aria-hidden="true" @click="emit('close')" />
  <aside
    class="drawer"
    :class="{ 'drawer--open': open }"
    :inert="!open"
    aria-label="Practice helper tools"
  >
    <header class="drawer__head">
      <div class="drawer__tabs" role="tablist">
        <button
          v-for="tab in availableTabs"
          :key="tab.id"
          type="button"
          role="tab"
          class="drawer__tab"
          :class="{ 'drawer__tab--active': activeTab === tab.id }"
          :aria-selected="activeTab === tab.id"
          @click="emit('update:activeTab', tab.id)"
        >
          <component :is="tab.icon" :size="16" :stroke-width="1.75" aria-hidden="true" />
          <span>{{ tab.label }}</span>
        </button>
      </div>
      <button type="button" class="drawer__close" aria-label="Close tools drawer" @click="emit('close')">
        <X :size="20" :stroke-width="1.75" />
      </button>
    </header>

    <div class="drawer__body">
      <div v-if="activeTab === 'scratchpad'" class="tool-pane">
        <p class="t-caption t-secondary">Question {{ questionNumber }}</p>
        <textarea
          :value="scratchpadText"
          class="scratch-area"
          rows="14"
          placeholder="Jot down rough work or notes…"
          aria-label="Question scratchpad notes"
          @input="emit('update:scratchpadText', ($event.target as HTMLTextAreaElement).value)"
        />
      </div>

      <div v-else-if="activeTab === 'calculator'" class="tool-pane">
        <div class="calc__top">
          <span class="t-caption t-secondary">Scientific Calculator</span>
          <div class="calc__unit">
            <button
              type="button"
              class="unit-btn"
              :class="{ 'unit-btn--active': angleUnit === 'rad' }"
              @click="angleUnit = 'rad'"
            >
              RAD
            </button>
            <button
              type="button"
              class="unit-btn"
              :class="{ 'unit-btn--active': angleUnit === 'deg' }"
              @click="angleUnit = 'deg'"
            >
              DEG
            </button>
          </div>
        </div>

        <form class="calc__screen" @submit.prevent="runCalc">
          <input
            v-model="expr"
            type="text"
            class="calc__input"
            placeholder="1/(1+exp(-0.68))"
            aria-label="Calculator expression"
          />
          <div class="calc__output">
            <span v-if="calcError" class="calc__err">{{ calcError }}</span>
            <template v-else-if="calcResult">
              <strong class="calc__val">{{ calcResult }}</strong>
              <button type="button" class="calc__copy" aria-label="Copy result" @click="copyValue(calcResult)">
                <Copy :size="14" :stroke-width="2" /> Copy
              </button>
            </template>
          </div>
        </form>

        <div class="calc__funcs">
          <button
            v-for="k in FUNC_KEYS"
            :key="k.label"
            type="button"
            class="calc__key calc__key--fn"
            @click="appendToken(k.insert)"
          >
            {{ k.label }}
          </button>
        </div>

        <div class="calc__pad">
          <button
            v-for="k in NUM_KEYS"
            :key="k"
            type="button"
            class="calc__key"
            :class="{ 'calc__key--fn': k === 'ANS' }"
            :disabled="k === 'ANS' && !calcResult"
            @click="onNumKey(k)"
          >
            {{ k === '*' ? '×' : k === '/' ? '÷' : k === 'ANS' ? 'Ans' : k }}
          </button>
          <button type="button" class="calc__key calc__key--util" @click="clearCalc">C</button>
          <button type="button" class="calc__key calc__key--util" aria-label="Delete character" @click="backspace">
            <Delete :size="16" :stroke-width="2" />
          </button>
          <button type="button" class="calc__key calc__key--eq" @click="runCalc">=</button>
        </div>

        <div v-if="history.length" class="calc__hist">
          <p class="t-caption t-secondary">Calculation history</p>
          <ul>
            <li v-for="(item, idx) in history" :key="idx">
              <button type="button" class="calc__hist-btn" @click="expr = item.expr">
                <span>{{ item.expr }}</span>
                <strong>= {{ item.result }}</strong>
              </button>
            </li>
          </ul>
        </div>
      </div>

      <div v-else-if="activeTab === 'cheatsheet' && cheatSheet" class="tool-pane">
        <div class="cheat-box">
          <RichContent :content="cheatSheet" />
        </div>
      </div>
    </div>
  </aside>
</template>

<style scoped>
.drawer-backdrop {
  position: fixed;
  inset: 0;
  z-index: 45;
  background: rgba(26, 31, 43, 0.36);
}
.drawer {
  position: fixed;
  top: 0;
  right: 0;
  bottom: 0;
  z-index: 55;
  display: flex;
  flex-direction: column;
  width: min(400px, 94vw);
  background: var(--bg-surface);
  border-left: 1px solid var(--border-default);
  box-shadow: var(--shadow-3);
  transform: translateX(100%);
  visibility: hidden;
  transition:
    transform 200ms ease,
    visibility 0s linear 200ms;
}
.drawer--open {
  transform: none;
  visibility: visible;
  transition: transform 200ms ease;
}
.drawer__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  padding: var(--space-3) var(--space-4);
  border-bottom: 1px solid var(--border-default);
}
.drawer__tabs {
  display: flex;
  gap: var(--space-1);
  overflow-x: auto;
}
.drawer__tab {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 36px;
  padding: 0 var(--space-3);
  border: 1px solid transparent;
  border-radius: var(--radius-md);
  background: transparent;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}
.drawer__tab:hover {
  background: var(--bg-page);
  color: var(--text-primary);
}
.drawer__tab--active {
  background: var(--action-primary-subtle);
  color: var(--text-on-primary-subtle);
}
.drawer__close {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border: 0;
  border-radius: var(--radius-md);
  background: transparent;
  color: var(--text-secondary);
  flex: none;
}
.drawer__close:hover {
  background: var(--bg-page);
  color: var(--text-primary);
}
.drawer__body {
  flex: 1 1 auto;
  overflow-y: auto;
  padding: var(--space-4);
}
.tool-pane {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}
.scratch-area {
  width: 100%;
  min-height: 320px;
  padding: var(--space-3);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  font-family: ui-monospace, 'Cascadia Code', Consolas, monospace;
  font-size: 14px;
  line-height: 22px;
  resize: vertical;
}
.scratch-area:focus {
  outline: none;
  border: 2px solid var(--action-primary);
}
.calc__top {
  display: flex;
  align-items: center;
  justify-content: space-between;
}
.calc__unit {
  display: inline-flex;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-sm);
  overflow: hidden;
}
.unit-btn {
  padding: 3px 10px;
  border: 0;
  background: var(--bg-surface);
  font-size: 12px;
  font-weight: 700;
  color: var(--text-secondary);
}
.unit-btn--active {
  background: var(--action-primary);
  color: var(--text-on-primary);
}
.calc__screen {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.calc__input {
  width: 100%;
  border: 0;
  background: transparent;
  font-family: ui-monospace, 'Cascadia Code', Consolas, monospace;
  font-size: 16px;
  font-weight: 600;
  outline: none;
}
.calc__output {
  display: flex;
  align-items: center;
  justify-content: space-between;
  min-height: 26px;
}
.calc__val {
  font-size: 20px;
  font-variant-numeric: tabular-nums;
  color: var(--action-primary);
}
.calc__err {
  font-size: 13px;
  color: var(--error);
}
.calc__copy {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 3px 8px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  font-size: 12px;
  font-weight: 600;
}
.calc__funcs {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 6px;
}
.calc__pad {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: 6px;
}
.calc__key {
  height: 40px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  font-size: 14px;
  font-weight: 700;
  display: inline-flex;
  align-items: center;
  justify-content: center;
}
.calc__key:hover {
  background: var(--bg-page);
  border-color: var(--border-strong);
}
.calc__key--fn {
  height: 34px;
  font-size: 13px;
  background: var(--bg-page);
  color: var(--text-secondary);
}
.calc__key--util {
  background: var(--bg-sunken);
}
.calc__key--eq {
  grid-column: span 2;
  background: var(--action-primary);
  border-color: var(--action-primary);
  color: var(--text-on-primary);
}
.calc__key--eq:hover {
  background: var(--action-primary-hover);
}
.calc__hist ul {
  margin: var(--space-1) 0 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.calc__hist-btn {
  display: flex;
  justify-content: space-between;
  gap: var(--space-2);
  width: 100%;
  padding: 6px var(--space-2);
  border: 1px solid var(--divider);
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  font-size: 13px;
  font-family: ui-monospace, 'Cascadia Code', Consolas, monospace;
}
.calc__hist-btn:hover {
  background: var(--bg-page);
}
.cheat-box {
  padding: var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
</style>
