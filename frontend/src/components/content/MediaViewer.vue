<script setup lang="ts">
import { computed, nextTick, ref, watch } from 'vue'
import { ImageOff, Maximize2 } from 'lucide-vue-next'
import type { Media } from '@/schemas/media.schema'
import { sanitizeSvg } from '@/domain/markdown'
import { useAuthStore } from '@/stores/auth'
import MediaLightbox from './MediaLightbox.vue'

let mermaidReady = false
let mermaidCounter = 0
let mermaidQueue: Promise<void> = Promise.resolve()

function enqueueMermaid<T>(task: () => Promise<T>): Promise<T> {
  const next = mermaidQueue.then(task, task)
  mermaidQueue = next.then(
    () => undefined,
    () => undefined,
  )
  return next
}

function blobToDataUrl(blob: Blob): Promise<string> {
  return new Promise((resolve, reject) => {
    const reader = new FileReader()
    reader.onload = () => resolve(typeof reader.result === 'string' ? reader.result : '')
    reader.onerror = () => reject(reader.error ?? new Error('Failed to read image blob'))
    reader.readAsDataURL(blob)
  })
}

const auth = useAuthStore()

const props = withDefaults(defineProps<{ media: Media; printable?: boolean }>(), {
  printable: false,
})
const emit = defineEmits<{ ready: [] }>()

const imgRef = ref<HTMLImageElement | null>(null)
const imageFailed = ref(false)
const printImageLoading = ref(false)
const inlinedImageSrc = ref('')
const mermaidSvg = ref('')
const mermaidError = ref('')
const lightboxOpen = ref(false)
let readyEmitted = false

function markReady() {
  if (readyEmitted) return
  readyEmitted = true
  emit('ready')
}

const resolvedImageSrc = computed(() => {
  if (props.media.kind !== 'image' || !props.media.src) return ''
  const raw = props.media.src.trim()
  if (raw.startsWith('asset:')) {
    const name = raw.slice('asset:'.length).trim()
    const uid = auth.user?.id
    return uid
      ? `/api/assets/${encodeURIComponent(name)}?u=${encodeURIComponent(uid)}`
      : `/api/assets/${encodeURIComponent(name)}`
  }
  return raw
})

const displayImageSrc = computed(() => {
  if (props.printable && inlinedImageSrc.value) return inlinedImageSrc.value
  return resolvedImageSrc.value
})

const inlineSvg = computed(() => {
  if (props.media.kind !== 'svg' || !props.media.code) return ''
  return sanitizeSvg(props.media.code)
})

const activeSvg = computed(() => (props.media.kind === 'svg' ? inlineSvg.value : mermaidSvg.value))
const canZoom = computed(() => {
  if (props.media.kind === 'image') return !!resolvedImageSrc.value && !imageFailed.value
  return !!activeSvg.value
})

async function renderMermaid(code: string, isCancelled: () => boolean) {
  mermaidError.value = ''
  mermaidSvg.value = ''
  try {
    const rendered = await enqueueMermaid(async () => {
      const { default: mermaid } = await import('mermaid')
      if (!mermaidReady) {
        mermaid.initialize({
          startOnLoad: false,
          securityLevel: 'strict',
          theme: 'neutral',
          htmlLabels: false,
          flowchart: { htmlLabels: false },
          fontFamily: 'Plus Jakarta Sans, system-ui, sans-serif',
        })
        mermaidReady = true
      }
      const id = `studyhub-mmd-${++mermaidCounter}`
      const { svg } = await mermaid.render(id, code)
      return sanitizeSvg(svg)
    })
    if (isCancelled()) return
    mermaidSvg.value = rendered
  } catch (e) {
    if (isCancelled()) return
    mermaidError.value = e instanceof Error ? e.message : 'Failed to render Mermaid diagram.'
  } finally {
    if (!isCancelled()) markReady()
  }
}

async function preparePrintableImage(src: string, isCancelled: () => boolean) {
  inlinedImageSrc.value = ''
  if (!src || src.startsWith('data:') || src.startsWith('blob:')) {
    printImageLoading.value = false
    await checkIfImageAlreadyComplete(isCancelled)
    return
  }

  printImageLoading.value = true
  try {
    const res = await fetch(src, { credentials: 'same-origin' })
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    const blob = await res.blob()
    const dataUrl = await blobToDataUrl(blob)
    if (isCancelled()) return
    if (dataUrl) inlinedImageSrc.value = dataUrl
  } catch {
    // Fall back to direct URL rendering if fetch/CORS fails
  } finally {
    if (!isCancelled()) {
      printImageLoading.value = false
      await checkIfImageAlreadyComplete(isCancelled)
    }
  }
}

async function checkIfImageAlreadyComplete(isCancelled: () => boolean) {
  await nextTick()
  if (isCancelled()) return
  const el = imgRef.value
  if (el && el.complete && el.naturalWidth > 0) {
    await el.decode().catch(() => undefined)
    if (!isCancelled()) markReady()
  }
}

async function onImageLoad() {
  const el = imgRef.value
  if (el) {
    await el.decode().catch(() => undefined)
  }
  markReady()
}

function onImageError() {
  imageFailed.value = true
  markReady()
}

watch(
  () => [props.media.kind, props.media.src, props.media.code, props.printable, resolvedImageSrc.value] as const,
  ([kind, , code, printable, imgSrc], _prev, onCleanup) => {
    let cancelled = false
    onCleanup(() => {
      cancelled = true
    })
    const isCancelled = () => cancelled

    readyEmitted = false
    imageFailed.value = false
    inlinedImageSrc.value = ''
    printImageLoading.value = false

    if (kind === 'mermaid') {
      if (code) {
        void renderMermaid(code, isCancelled)
      } else {
        markReady()
      }
    } else if (kind === 'svg') {
      markReady()
    } else if (!imgSrc) {
      markReady()
    } else if (printable) {
      void preparePrintableImage(imgSrc, isCancelled)
    } else {
      void checkIfImageAlreadyComplete(isCancelled)
    }
  },
  { immediate: true },
)
</script>

<template>
  <figure class="media" :class="{ 'media--printable': printable }">
    <div v-if="media.kind === 'image'" class="media__frame">
      <div v-if="imageFailed || !resolvedImageSrc" class="media__fallback" role="img" :aria-label="media.alt">
        <ImageOff :size="28" :stroke-width="1.75" aria-hidden="true" />
        <p class="media__fallback-title">Could not load image</p>
        <p class="media__fallback-alt">{{ media.alt }}</p>
      </div>
      <div v-else-if="printable" class="media__print-box">
        <div v-if="printImageLoading" class="media__loading">Loading image…</div>
        <img
          v-else
          ref="imgRef"
          :src="displayImageSrc"
          :alt="media.alt"
          class="media__img"
          loading="eager"
          decoding="sync"
          @load="onImageLoad"
          @error="onImageError"
        />
      </div>
      <button
        v-else
        type="button"
        class="media__trigger"
        :aria-label="`Enlarge image: ${media.alt}`"
        @click="lightboxOpen = true"
      >
        <img
          ref="imgRef"
          :src="displayImageSrc"
          :alt="media.alt"
          class="media__img"
          loading="lazy"
          @load="onImageLoad"
          @error="onImageError"
        />
        <span class="media__zoom-hint" aria-hidden="true">
          <Maximize2 :size="14" :stroke-width="2" /> Zoom
        </span>
      </button>
    </div>

    <div v-else-if="media.kind === 'svg'" class="media__frame">
      <div v-if="printable && inlineSvg" class="media__print-box">
        <!-- eslint-disable-next-line vue/no-v-html -->
        <div class="media__svg" role="img" :aria-label="media.alt" v-html="inlineSvg" />
      </div>
      <button
        v-else-if="inlineSvg"
        type="button"
        class="media__trigger"
        :aria-label="`Enlarge diagram: ${media.alt}`"
        @click="lightboxOpen = true"
      >
        <!-- eslint-disable-next-line vue/no-v-html -->
        <div class="media__svg" role="img" :aria-label="media.alt" v-html="inlineSvg" />
        <span class="media__zoom-hint" aria-hidden="true">
          <Maximize2 :size="14" :stroke-width="2" /> Zoom
        </span>
      </button>
    </div>

    <div v-else class="media__frame">
      <div v-if="mermaidError" class="media__fallback" role="img" :aria-label="media.alt">
        <ImageOff :size="24" :stroke-width="1.75" aria-hidden="true" />
        <p class="media__fallback-title">Failed to render Mermaid diagram</p>
        <p class="media__fallback-alt">{{ media.alt }}</p>
      </div>
      <div v-else-if="printable && mermaidSvg" class="media__print-box">
        <!-- eslint-disable-next-line vue/no-v-html -->
        <div class="media__svg" role="img" :aria-label="media.alt" v-html="mermaidSvg" />
      </div>
      <button
        v-else-if="mermaidSvg"
        type="button"
        class="media__trigger"
        :aria-label="`Enlarge diagram: ${media.alt}`"
        @click="lightboxOpen = true"
      >
        <!-- eslint-disable-next-line vue/no-v-html -->
        <div class="media__svg" role="img" :aria-label="media.alt" v-html="mermaidSvg" />
        <span class="media__zoom-hint" aria-hidden="true">
          <Maximize2 :size="14" :stroke-width="2" /> Zoom
        </span>
      </button>
      <div v-else class="media__loading">Rendering diagram…</div>
    </div>

    <figcaption v-if="media.caption" class="media__caption">{{ media.caption }}</figcaption>

    <MediaLightbox
      v-if="canZoom && !printable"
      v-model:open="lightboxOpen"
      :alt="media.alt"
      :caption="media.caption"
      :image-src="media.kind === 'image' ? resolvedImageSrc : undefined"
      :svg-html="media.kind !== 'image' ? activeSvg : undefined"
    />
  </figure>
</template>

<style scoped>
.media {
  margin: var(--space-3) 0 0;
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.media--printable {
  display: block;
}
.media--printable .media__caption {
  margin-top: var(--space-2);
}
.media__frame {
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  overflow: hidden;
}
.media--printable .media__frame {
  overflow: visible;
}
.media__trigger {
  position: relative;
  display: block;
  width: 100%;
  padding: var(--space-3);
  border: 0;
  background: transparent;
  text-align: center;
}
.media__print-box {
  padding: var(--space-3);
  text-align: center;
}
.media__trigger:hover .media__zoom-hint {
  opacity: 1;
}
.media__img {
  max-width: 100%;
  width: auto;
  height: auto;
  max-height: 360px;
  margin: 0 auto;
  object-fit: contain;
  border-radius: var(--radius-sm);
}
.media__svg {
  overflow-x: auto;
  display: flex;
  justify-content: center;
}
.media--printable .media__svg {
  display: block;
  overflow: visible;
  text-align: center;
}
.media__svg :deep(svg) {
  max-width: 100%;
  height: auto;
  margin: 0 auto;
}
.media__zoom-hint {
  position: absolute;
  right: var(--space-3);
  bottom: var(--space-3);
  display: inline-flex;
  align-items: center;
  gap: var(--space-1);
  padding: 4px var(--space-2);
  border-radius: var(--radius-sm);
  background: rgba(26, 31, 43, 0.78);
  color: var(--text-on-primary);
  font-size: 12px;
  font-weight: 600;
  opacity: 0.82;
  transition: opacity 120ms ease;
}
.media__fallback {
  display: flex;
  flex-direction: column;
  align-items: center;
  gap: var(--space-1);
  padding: var(--space-6) var(--space-4);
  background: var(--bg-page);
  color: var(--text-secondary);
  text-align: center;
}
.media__fallback-title {
  font-size: 14px;
  font-weight: 600;
  color: var(--text-primary);
}
.media__fallback-alt {
  max-width: 480px;
  font-size: 13px;
  line-height: 18px;
}
.media__loading {
  padding: var(--space-5);
  text-align: center;
  font-size: 13px;
  color: var(--text-secondary);
}
.media__caption {
  font-size: 13px;
  line-height: 18px;
  color: var(--text-secondary);
  text-align: center;
}
</style>
