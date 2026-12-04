<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { RotateCcw, X, ZoomIn, ZoomOut } from 'lucide-vue-next'

const props = defineProps<{
  alt: string
  caption?: string
  imageSrc?: string
  svgHtml?: string
}>()
const open = defineModel<boolean>('open', { required: true })

const scale = ref(1)
const dialogRef = ref<HTMLDialogElement | null>(null)

function zoomIn() {
  scale.value = Math.min(3, Math.round((scale.value + 0.25) * 100) / 100)
}
function zoomOut() {
  scale.value = Math.max(0.5, Math.round((scale.value - 0.25) * 100) / 100)
}
function resetZoom() {
  scale.value = 1
}

function show() {
  scale.value = 1
  if (dialogRef.value && !dialogRef.value.open) dialogRef.value.showModal()
}
function hide() {
  if (dialogRef.value?.open) dialogRef.value.close()
}

watch(open, (val) => (val ? show() : hide()), { flush: 'post' })
onMounted(() => {
  if (open.value) show()
})
onBeforeUnmount(hide)

function onCancel(e: Event) {
  e.preventDefault()
  open.value = false
}
function onBackdrop(e: MouseEvent) {
  if (e.target === dialogRef.value) open.value = false
}
</script>

<template>
  <dialog
    ref="dialogRef"
    class="lightbox"
    :aria-label="props.caption || props.alt"
    @cancel="onCancel"
    @click="onBackdrop"
  >
    <div class="lightbox__shell">
      <header class="lightbox__bar">
        <p class="lightbox__title">{{ caption || alt }}</p>
        <div class="lightbox__controls">
          <button type="button" class="lightbox__btn" aria-label="Perkecil" @click="zoomOut">
            <ZoomOut :size="18" :stroke-width="1.75" />
          </button>
          <span class="lightbox__pct">{{ Math.round(scale * 100) }}%</span>
          <button type="button" class="lightbox__btn" aria-label="Perbesar" @click="zoomIn">
            <ZoomIn :size="18" :stroke-width="1.75" />
          </button>
          <button type="button" class="lightbox__btn" aria-label="Reset zoom" @click="resetZoom">
            <RotateCcw :size="18" :stroke-width="1.75" />
          </button>
          <button type="button" class="lightbox__btn" aria-label="Tutup" @click="open = false">
            <X :size="20" :stroke-width="1.75" />
          </button>
        </div>
      </header>
      <div class="lightbox__stage">
        <div class="lightbox__canvas" :style="{ transform: `scale(${scale})` }">
          <img v-if="imageSrc" :src="imageSrc" :alt="alt" class="lightbox__img" />
          <!-- eslint-disable-next-line vue/no-v-html -->
          <div v-else-if="svgHtml" class="lightbox__svg" v-html="svgHtml" />
        </div>
      </div>
    </div>
  </dialog>
</template>

<style scoped>
.lightbox {
  width: min(1040px, calc(100vw - 24px));
  height: min(86dvh, 780px);
  padding: 0;
  border: 0;
  border-radius: var(--radius-lg);
  background: var(--bg-surface);
  color: var(--text-primary);
  box-shadow: var(--shadow-3);
  overflow: hidden;
}
.lightbox::backdrop {
  background: rgba(15, 23, 42, 0.72);
}
.lightbox__shell {
  display: flex;
  flex-direction: column;
  height: 100%;
}
.lightbox__bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  border-bottom: 1px solid var(--border-default);
  background: var(--bg-surface);
}
.lightbox__title {
  font-size: 14px;
  line-height: 20px;
  font-weight: 600;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.lightbox__controls {
  display: flex;
  align-items: center;
  gap: var(--space-1);
  flex: none;
}
.lightbox__pct {
  min-width: 46px;
  text-align: center;
  font-size: 13px;
  font-weight: 600;
  font-variant-numeric: tabular-nums;
  color: var(--text-secondary);
}
.lightbox__btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 38px;
  height: 38px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  color: var(--text-primary);
}
.lightbox__btn:hover {
  background: var(--bg-page);
}
.lightbox__stage {
  flex: 1 1 auto;
  overflow: auto;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-6);
  background: var(--bg-page);
  touch-action: pan-x pan-y pinch-zoom;
}
.lightbox__canvas {
  transform-origin: center center;
  transition: transform 140ms ease;
  max-width: 100%;
}
.lightbox__img {
  max-width: 100%;
  max-height: 68dvh;
  object-fit: contain;
  border-radius: var(--radius-sm);
}
.lightbox__svg {
  min-width: min(720px, 82vw);
  padding: var(--space-4);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
}
.lightbox__svg :deep(svg) {
  width: 100%;
  height: auto;
  margin: 0 auto;
}
</style>
