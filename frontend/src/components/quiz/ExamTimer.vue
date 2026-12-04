<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { Clock, Pause, Play, Timer } from 'lucide-vue-next'
import { computeTimerSnapshot, type TimerSnapshot } from '@/domain/timer'

const props = withDefaults(
  defineProps<{
    startedAt: string
    endsAt: string | null
    pausedAt: string | null
    totalPausedMs: number
    configuredMinutes: number | null
    allowPause?: boolean
    active?: boolean
  }>(),
  { allowPause: false, active: true },
)

const emit = defineEmits<{
  expired: []
  'toggle-pause': []
}>()

const nowMs = ref(Date.now())
let intervalId: ReturnType<typeof setInterval> | null = null
let expiredEmitted = false

function tick() {
  nowMs.value = Date.now()
}

const snapshot = computed<TimerSnapshot>(() =>
  computeTimerSnapshot({
    startedAt: props.startedAt,
    endsAt: props.endsAt,
    pausedAt: props.pausedAt,
    totalPausedMs: props.totalPausedMs,
    configuredMinutes: props.configuredMinutes,
    nowMs: nowMs.value,
  }),
)

watch(
  () => snapshot.value.severity,
  (sev) => {
    if (props.active && props.endsAt && sev === 'expired' && !expiredEmitted) {
      expiredEmitted = true
      emit('expired')
    }
  },
  { immediate: true },
)

watch(
  () => props.endsAt,
  () => {
    expiredEmitted = false
    tick()
  },
)

function onVisibility() {
  if (!document.hidden) tick()
}

onMounted(() => {
  intervalId = setInterval(tick, 250)
  document.addEventListener('visibilitychange', onVisibility)
})

onBeforeUnmount(() => {
  if (intervalId) clearInterval(intervalId)
  document.removeEventListener('visibilitychange', onVisibility)
})

defineExpose({ snapshot })
</script>

<template>
  <div
    class="exam-timer"
    :class="[
      `exam-timer--${snapshot.severity}`,
      { 'exam-timer--paused': snapshot.paused, 'exam-timer--untimed': !snapshot.timed },
    ]"
    role="timer"
    :aria-label="snapshot.timed ? `Sisa waktu ${snapshot.formatted}` : `Durasi berjalan ${snapshot.formatted}`"
  >
    <Timer v-if="snapshot.timed" :size="18" :stroke-width="2" aria-hidden="true" />
    <Clock v-else :size="18" :stroke-width="2" aria-hidden="true" />
    <span class="exam-timer__value">{{ snapshot.formatted }}</span>
    <span v-if="snapshot.paused" class="exam-timer__tag">Dijeda</span>
    <button
      v-if="allowPause && active"
      type="button"
      class="exam-timer__pause"
      :aria-label="snapshot.paused ? 'Lanjutkan timer' : 'Jeda timer'"
      :title="snapshot.paused ? 'Lanjutkan' : 'Jeda'"
      @click="emit('toggle-pause')"
    >
      <Play v-if="snapshot.paused" :size="15" :stroke-width="2" />
      <Pause v-else :size="15" :stroke-width="2" />
    </button>
  </div>
</template>

<style scoped>
.exam-timer {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  min-height: 40px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  color: var(--text-primary);
  font-variant-numeric: tabular-nums;
  white-space: nowrap;
}
.exam-timer__value {
  font-size: 16px;
  line-height: 22px;
  font-weight: 700;
  letter-spacing: 0.3px;
}
.exam-timer__tag {
  padding: 1px 6px;
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  font-size: 11px;
  font-weight: 600;
  color: var(--text-secondary);
}
.exam-timer--warning {
  background: var(--warning-subtle);
  border-color: var(--warning);
  color: var(--warning);
}
.exam-timer--critical,
.exam-timer--expired {
  background: var(--error-subtle);
  border-color: var(--error);
  color: var(--error);
}
.exam-timer--critical:not(.exam-timer--paused) {
  animation: timer-pulse 1.6s ease-in-out infinite;
}
@keyframes timer-pulse {
  0%,
  100% {
    opacity: 1;
  }
  50% {
    opacity: 0.58;
  }
}
.exam-timer__pause {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 28px;
  margin-left: var(--space-1);
  border: 1px solid currentColor;
  border-radius: var(--radius-sm);
  background: transparent;
  color: inherit;
}
.exam-timer__pause:hover {
  background: rgba(26, 31, 43, 0.08);
}
</style>
