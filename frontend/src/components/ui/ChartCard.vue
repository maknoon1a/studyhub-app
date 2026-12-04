<script setup lang="ts">
import { ref, useId } from 'vue'
import { Table2 } from 'lucide-vue-next'

// Judul grafik berupa kesimpulan, subjudul menyebut apa yang diplot (catatan implementasi Figma KD1-19).
defineProps<{ title: string; subtitle: string }>()
const showTable = ref(false)
const tableId = useId()
</script>

<template>
  <section class="panel chart-card" :aria-label="title">
    <header class="chart-card__head">
      <div class="chart-card__titles">
        <h2 class="chart-card__title">{{ title }}</h2>
        <p class="chart-card__subtitle">{{ subtitle }}</p>
      </div>
      <button
        v-if="$slots.table"
        type="button"
        class="chart-card__toggle"
        :aria-expanded="showTable"
        :aria-controls="tableId"
        @click="showTable = !showTable"
      >
        <Table2 :size="16" :stroke-width="1.75" aria-hidden="true" />
        {{ showTable ? 'Lihat grafik' : 'Lihat sebagai tabel' }}
      </button>
    </header>
    <div v-show="!showTable" class="chart-card__body"><slot /></div>
    <div v-if="$slots.table" v-show="showTable" :id="tableId" class="chart-card__table">
      <slot name="table" />
    </div>
  </section>
</template>

<style scoped>
.chart-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  min-width: 0;
  padding: var(--space-5) var(--space-6);
}
.chart-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2) var(--space-4);
}
.chart-card__titles {
  min-width: 0;
  flex: 1 1 220px;
}
.chart-card__title {
  font-size: 18px;
  line-height: 26px;
  font-weight: 600;
}
.chart-card__subtitle {
  font-size: 12px;
  line-height: 16px;
  font-weight: 500;
  letter-spacing: 0.12px;
  color: var(--text-secondary);
}
.chart-card__toggle {
  display: inline-flex;
  align-items: center;
  gap: var(--space-1);
  min-height: 44px;
  padding: 0 var(--space-2);
  margin: -10px calc(var(--space-2) * -1) 0 0;
  border: 0;
  border-radius: var(--radius-md);
  background: transparent;
  font-size: 14px;
  line-height: 20px;
  font-weight: 600;
  color: var(--action-primary);
}
.chart-card__toggle:hover {
  background: var(--action-primary-subtle);
}
.chart-card__body {
  position: relative;
  min-width: 0;
}
.chart-card__table :deep(table) {
  width: 100%;
  border-collapse: collapse;
  font-size: 14px;
  line-height: 20px;
}
.chart-card__table :deep(th),
.chart-card__table :deep(td) {
  padding: var(--space-2) var(--space-3);
  border-top: 1px solid var(--divider);
  text-align: left;
}
.chart-card__table :deep(th) {
  font-weight: 600;
  color: var(--text-secondary);
  border-top: 0;
}
.chart-card__table :deep(.num) {
  text-align: right;
  font-variant-numeric: tabular-nums;
}
@media (max-width: 640px) {
  .chart-card {
    padding: var(--space-5) var(--space-4);
  }
}
</style>
