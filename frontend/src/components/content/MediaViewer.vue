<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { ImageOff, Maximize2 } from 'lucide-vue-next'
import type { Media } from '@/schemas/media.schema'
import { sanitizeSvg } from '@/domain/markdown'
import { useAuthStore } from '@/stores/auth'
import MediaLightbox from './MediaLightbox.vue'

let mermaidReady = false
let mermaidCounter = 0

const auth = useAuthStore()

const props = withDefaults(defineProps<{ media: Media; printable?: boolean }>(), {
  printable: false,
})
const emit = defineEmits<{ ready: [] }>()

const imageFailed = ref(false)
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

const inlineSvg = computed(() => {
  if (props.media.kind !== 'svg' || !props.media.code) return ''
  return sanitizeSvg(props.media.code)
})

const activeSvg = computed(() => (props.media.kind === 'svg' ? inlineSvg.value : mermaidSvg.value))
const canZoom = computed(() => {
  if (props.media.kind === 'image') return !!resolvedImageSrc.value && !imageFailed.value
  return !!activeSvg.value
})

async function renderMermaid() {
  if (props.media.kind !== 'mermaid' || !props.media.code) return
  mermaidError.value = ''
  mermaidSvg.value = ''
  try {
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
    const { svg } = await mermaid.render(id, props.media.code)
    mermaidSvg.value = sanitizeSvg(svg)
  } catch (e) {
    mermaidError.value = e instanceof Error ? e.message : 'Failed to render Mermaid diagram.'
  } finally {
    markReady()
  }
}

function onImageLoad() {
  markReady()
}

function onImageError() {
  imageFailed.value = true
  markReady()
}

watch(
  () => [props.media.kind, props.media.src, props.media.code],
  () => {
    readyEmitted = false
    imageFailed.value = false
    if (props.media.kind === 'mermaid') {
      void renderMermaid()
    } else if (props.media.kind === 'svg' || !resolvedImageSrc.value) {
      markReady()
    }
  },
  { immediate: true },
)
</script>

<template>
  <figure class="media">
    <div v-if="media.kind === 'image'" class="media__frame">
      <div v-if="imageFailed || !resolvedImageSrc" class="media__fallback" role="img" :aria-label="media.alt">
        <ImageOff :size="28" :stroke-width="1.75" aria-hidden="true" />
        <p class="media__fallback-title">Could not load image</p>
        <p class="media__fallback-alt">{{ media.alt }}</p>
      </div>
      <div v-else-if="printable" class="media__print-box">
        <img
          :src="resolvedImageSrc"
          :alt="media.alt"
          class="media__img"
          loading="eager"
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
          :src="resolvedImageSrc"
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
.media__frame {
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  overflow: hidden;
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
.media__svg :deep(svg) {
  max-width: 100%;
  height: auto;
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
