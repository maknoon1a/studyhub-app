<script setup lang="ts" generic="T extends object">
export interface Column {
  key: string
  label: string
  align?: 'left' | 'right'
  width?: string
  /** Label tetap dibacakan pembaca layar walau tidak tampil (kolom aksi). */
  srOnlyLabel?: boolean
}

const props = defineProps<{
  columns: Column[]
  rows: T[]
  rowKey: keyof T & string
  caption: string
  /** Nomor baris dimulai dari angka ini (dipakai bersama pagination). */
  startIndex?: number
}>()

const cellValue = (row: T, key: string) => (row as Record<string, unknown>)[key] ?? '-'
const keyOf = (row: T) => String((row as Record<string, unknown>)[props.rowKey])
</script>

<template>
  <div class="table-wrap" tabindex="0" :aria-label="caption" role="region">
    <table class="table">
      <caption class="visually-hidden">
        {{
          caption
        }}
      </caption>
      <thead>
        <tr>
          <th
            v-for="col in columns"
            :key="col.key"
            scope="col"
            :class="{ 'is-right': col.align === 'right' }"
            :style="col.width ? { width: col.width } : undefined"
          >
            <slot :name="`head-${col.key}`" :column="col">
              <span :class="{ 'visually-hidden': col.srOnlyLabel }">{{ col.label }}</span>
            </slot>
          </th>
        </tr>
      </thead>
      <tbody>
        <tr v-for="(row, index) in rows" :key="keyOf(row)">
          <td v-for="col in columns" :key="col.key" :class="{ 'is-right': col.align === 'right' }">
            <slot :name="`cell-${col.key}`" :row="row" :index="(startIndex ?? 0) + index">
              {{ cellValue(row, col.key) }}
            </slot>
          </td>
        </tr>
      </tbody>
    </table>
  </div>
</template>

<style scoped>
/* position: relative menahan elemen visually-hidden (caption, label kolom aksi) di dalam area gulir;
   tanpanya elemen absolut itu ikut melebarkan halaman di layar sempit. */
.table-wrap {
  position: relative;
  overflow-x: auto;
  background: var(--bg-surface);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-lg);
}
.table-wrap:focus-visible {
  outline: 2px solid var(--focus-ring);
  outline-offset: 2px;
}
.table {
  width: 100%;
  min-width: 720px;
  border-collapse: collapse;
  font-size: 14px;
  line-height: 20px;
}
th {
  height: 44px;
  padding: 0 var(--space-4);
  background: var(--bg-sunken);
  font-weight: 600;
  color: var(--text-secondary);
  text-align: left;
  white-space: nowrap;
}
td {
  height: 56px;
  padding: var(--space-2) var(--space-4);
  border-top: 1px solid var(--divider);
  color: var(--text-primary);
  vertical-align: middle;
}
tbody tr:hover td {
  background: var(--bg-page);
}
.is-right {
  text-align: right;
  font-variant-numeric: tabular-nums;
}
</style>
