<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import {
  CategoryScale,
  Chart,
  Filler,
  LinearScale,
  LineController,
  LineElement,
  PointElement,
  Tooltip,
  type ChartConfiguration,
} from 'chart.js'
import type { Attempt } from '@/schemas/attempt.schema'
import { angka, durasi, persen, tanggalJam } from '@/utils/format'
import ChartCard from '@/components/ui/ChartCard.vue'

Chart.register(LineController, LineElement, PointElement, LinearScale, CategoryScale, Tooltip, Filler)

const props = defineProps<{ attempts: Attempt[] }>()

const canvasRef = ref<HTMLCanvasElement | null>(null)
let chart: Chart<'line'> | null = null

const chronological = computed(() =>
  props.attempts
    .filter((a) => a.status === 'SUBMITTED' && a.scoreEarned !== null && a.scoreMax && a.scoreMax > 0)
    .slice()
    .sort((a, b) => Date.parse(a.submittedAt ?? a.updatedAt) - Date.parse(b.submittedAt ?? b.updatedAt)),
)

const points = computed(() =>
  chronological.value.map((att, idx) => {
    const earned = att.scoreEarned ?? 0
    const max = att.scoreMax ?? 1
    const pct = Math.round((earned / max) * 1000) / 10
    return {
      index: idx + 1,
      label: `#${idx + 1}`,
      attempt: att,
      earned,
      max,
      pct,
    }
  }),
)

const headline = computed(() => {
  const list = points.value
  if (list.length === 0) return 'No score trend yet'
  if (list.length === 1) return `First attempt score: ${persen(list[0]!.pct)}`
  const first = list[0]!.pct
  const last = list[list.length - 1]!.pct
  const best = Math.max(...list.map((p) => p.pct))
  const delta = Math.round((last - first) * 10) / 10
  if (delta > 0.5) return `Score trending up +${angka(delta)}% (best ${persen(best)})`
  if (delta < -0.5) return `Latest score dipped ${angka(Math.abs(delta))}% (best ${persen(best)})`
  return `Score steady around ${persen(last)} (best ${persen(best)})`
})

const subtitle = computed(
  () => `Score percentage across ${points.value.length} completed attempts (chronological)`,
)

function renderChart() {
  if (!canvasRef.value) return
  if (chart) {
    chart.destroy()
    chart = null
  }
  const list = points.value
  if (list.length === 0) return

  const config: ChartConfiguration<'line'> = {
    type: 'line',
    data: {
      labels: list.map((p) => p.label),
      datasets: [
        {
          label: 'Score (%)',
          data: list.map((p) => p.pct),
          borderColor: '#255087',
          backgroundColor: 'rgba(37, 80, 135, 0.12)',
          pointBackgroundColor: '#255087',
          pointBorderColor: '#ffffff',
          pointBorderWidth: 2,
          pointRadius: 5,
          pointHoverRadius: 7,
          borderWidth: 2.5,
          tension: 0.25,
          fill: true,
        },
      ],
    },
    options: {
      responsive: true,
      maintainAspectRatio: false,
      animation: { duration: 250 },
      scales: {
        y: {
          min: 0,
          max: 100,
          ticks: {
            stepSize: 25,
            callback: (v) => `${v}%`,
            color: '#4e5667',
            font: { family: 'Plus Jakarta Sans, sans-serif', size: 12 },
          },
          grid: { color: '#e6e9ef' },
        },
        x: {
          ticks: {
            color: '#4e5667',
            font: { family: 'Plus Jakarta Sans, sans-serif', size: 12, weight: 600 },
          },
          grid: { display: false },
        },
      },
      plugins: {
        legend: { display: false },
        tooltip: {
          backgroundColor: '#1a1f2b',
          padding: 10,
          callbacks: {
            title: (items) => {
              const p = list[items[0]?.dataIndex ?? 0]
              if (!p) return ''
              return `Attempt #${p.index}${p.attempt.sourceAttemptId ? ' (Retry missed)' : ''}`
            },
            label: (item) => {
              const p = list[item.dataIndex]
              if (!p) return ''
              return [
                `Score: ${persen(p.pct)} (${angka(p.earned)}/${angka(p.max)} pts)`,
                `Duration: ${durasi(p.attempt.elapsedSeconds)}`,
                `Submitted: ${tanggalJam(p.attempt.submittedAt ?? p.attempt.updatedAt)}`,
              ]
            },
          },
        },
      },
    },
  }

  chart = new Chart(canvasRef.value, config)
}

onMounted(renderChart)
watch(points, renderChart, { deep: true })
onBeforeUnmount(() => {
  chart?.destroy()
  chart = null
})
</script>

<template>
  <ChartCard :title="headline" :subtitle="subtitle">
    <div class="chart-wrap">
      <canvas ref="canvasRef" aria-label="Attempt score trend chart" role="img" />
    </div>

    <template #table>
      <table>
        <thead>
          <tr>
            <th>Attempt</th>
            <th>Submitted</th>
            <th>Mode</th>
            <th class="num">Score</th>
            <th class="num">Percentage</th>
            <th class="num">Duration</th>
          </tr>
        </thead>
        <tbody>
          <tr v-for="p in points" :key="p.attempt.id">
            <td><strong>{{ p.label }}</strong></td>
            <td>{{ tanggalJam(p.attempt.submittedAt ?? p.attempt.updatedAt) }}</td>
            <td>{{ p.attempt.sourceAttemptId ? 'Retry missed' : 'Full package' }}</td>
            <td class="num">{{ angka(p.earned) }}/{{ angka(p.max) }}</td>
            <td class="num"><strong>{{ persen(p.pct) }}</strong></td>
            <td class="num">{{ durasi(p.attempt.elapsedSeconds) }}</td>
          </tr>
        </tbody>
      </table>
    </template>
  </ChartCard>
</template>

<style scoped>
.chart-wrap {
  position: relative;
  width: 100%;
  height: 220px;
}
</style>
