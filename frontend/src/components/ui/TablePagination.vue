<script setup lang="ts">
import { computed } from 'vue'
import { ChevronLeft, ChevronRight } from 'lucide-vue-next'

const props = withDefaults(defineProps<{ total: number; pageSize?: number; noun?: string }>(), {
  pageSize: 10,
  noun: 'data',
})
const page = defineModel<number>('page', { default: 1 })

const pageCount = computed(() => Math.max(1, Math.ceil(props.total / props.pageSize)))
const from = computed(() => (props.total === 0 ? 0 : (page.value - 1) * props.pageSize + 1))
const to = computed(() => Math.min(props.total, page.value * props.pageSize))

// Halaman pertama, terakhir, dan dua tetangga halaman aktif; sisanya diganti elipsis.
const items = computed<(number | 'gap')[]>(() => {
  const count = pageCount.value
  const current = page.value
  const wanted = new Set([1, count, current - 1, current, current + 1])
  const result: (number | 'gap')[] = []
  let last = 0
  for (let n = 1; n <= count; n++) {
    if (!wanted.has(n)) continue
    if (n - last > 1) result.push('gap')
    result.push(n)
    last = n
  }
  return result
})

function go(n: number) {
  page.value = Math.min(Math.max(1, n), pageCount.value)
}
</script>

<template>
  <nav class="pager" :aria-label="`Halaman ${noun}`">
    <p class="pager__info" aria-live="polite">
      Menampilkan {{ from }}–{{ to }} dari {{ total }} {{ noun }}
    </p>
    <div v-if="pageCount > 1" class="pager__buttons">
      <button type="button" class="pager__btn" :disabled="page === 1" @click="go(page - 1)">
        <ChevronLeft :size="16" :stroke-width="1.75" aria-hidden="true" />
        <span>Sebelumnya</span>
      </button>
      <template v-for="(item, i) in items" :key="i">
        <span v-if="item === 'gap'" class="pager__gap" aria-hidden="true">…</span>
        <button
          v-else
          type="button"
          class="pager__btn pager__num"
          :class="{ 'is-current': item === page }"
          :aria-current="item === page ? 'page' : undefined"
          :aria-label="`Halaman ${item}`"
          @click="go(item)"
        >
          {{ item }}
        </button>
      </template>
      <button type="button" class="pager__btn" :disabled="page === pageCount" @click="go(page + 1)">
        <span>Berikutnya</span>
        <ChevronRight :size="16" :stroke-width="1.75" aria-hidden="true" />
      </button>
    </div>
  </nav>
</template>

<style scoped>
.pager {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-3) var(--space-4);
}
.pager__info {
  flex: 1 1 auto;
  font-size: 14px;
  line-height: 20px;
  color: var(--text-secondary);
}
.pager__buttons {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-1);
}
.pager__btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: var(--space-1);
  min-width: 44px;
  min-height: 44px;
  padding: 0 var(--space-2);
  border: 0;
  border-radius: var(--radius-md);
  background: transparent;
  font-size: 14px;
  line-height: 20px;
  font-weight: 600;
  letter-spacing: 0.07px;
  color: var(--text-primary);
}
.pager__btn:hover:not(:disabled) {
  background: var(--bg-sunken);
}
.pager__btn:disabled {
  color: var(--text-disabled);
}
.pager__num.is-current {
  background: var(--action-primary);
  color: var(--text-on-primary);
}
.pager__gap {
  min-width: 32px;
  text-align: center;
  color: var(--text-secondary);
}
@media (max-width: 640px) {
  .pager__btn span {
    display: none;
  }
}
</style>
