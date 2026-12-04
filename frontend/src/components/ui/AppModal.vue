<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref, useId, watch } from 'vue'

const props = withDefaults(
  defineProps<{
    title: string
    description?: string
    busy?: boolean
    persistent?: boolean
    size?: 'sm' | 'md' | 'lg'
  }>(),
  { size: 'md', persistent: false },
)
const open = defineModel<boolean>('open', { required: true })

const dialogRef = ref<HTMLDialogElement | null>(null)
const titleId = useId()
const descId = useId()
// Modal bisa dilepas dari DOM (v-if) tanpa close(), jadi fokus dikembalikan ke pemicu secara manual.
let returnFocusTo: HTMLElement | null = null

function show() {
  const el = dialogRef.value
  if (!el || el.open) return
  returnFocusTo = document.activeElement instanceof HTMLElement ? document.activeElement : null
  el.showModal()
}

function hide() {
  const el = dialogRef.value
  if (el?.open) el.close()
  if (returnFocusTo?.isConnected) returnFocusTo.focus()
  returnFocusTo = null
}

// <dialog> bawaan memberi focus trap dan Escape.
watch(open, (value) => (value ? show() : hide()), { flush: 'post' })

onMounted(() => {
  if (open.value) show()
})
onBeforeUnmount(hide)

function onCancel(event: Event) {
  event.preventDefault()
  if (!props.busy && !props.persistent) open.value = false
}

function onBackdrop(event: MouseEvent) {
  if (event.target === dialogRef.value && !props.busy && !props.persistent) open.value = false
}
</script>

<template>
  <dialog
    ref="dialogRef"
    class="modal"
    :class="`modal--${props.size}`"
    :aria-labelledby="titleId"
    :aria-describedby="description ? descId : undefined"
    @cancel="onCancel"
    @click="onBackdrop"
  >
    <div class="modal__panel">
      <h2 :id="titleId" class="modal__title">{{ title }}</h2>
      <p v-if="description" :id="descId" class="modal__desc">{{ description }}</p>
      <div v-if="$slots.default" class="modal__body"><slot /></div>
      <div class="modal__footer"><slot name="footer" /></div>
    </div>
  </dialog>
</template>

<style scoped>
.modal {
  width: min(560px, calc(100vw - 32px));
  max-height: calc(100dvh - 32px);
  padding: 0;
  border: 0;
  border-radius: var(--radius-lg);
  background: var(--bg-surface-raised);
  color: var(--text-primary);
  box-shadow: var(--shadow-3);
}
.modal--sm {
  width: min(460px, calc(100vw - 32px));
}
.modal--md {
  width: min(580px, calc(100vw - 32px));
}
.modal--lg {
  width: min(740px, calc(100vw - 32px));
}
.modal::backdrop {
  background: rgba(26, 31, 43, 0.48);
}
.modal__panel {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-6);
}
.modal__title {
  font-size: 20px;
  line-height: 28px;
  font-weight: 600;
}
.modal__desc {
  font-size: 16px;
  line-height: 24px;
  color: var(--text-secondary);
}
.modal__body {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
.modal__footer {
  display: flex;
  justify-content: flex-end;
  flex-wrap: wrap;
  gap: var(--space-3);
}
@media (max-width: 480px) {
  .modal__panel {
    padding: var(--space-5);
  }
  .modal__footer {
    flex-direction: column-reverse;
  }
  .modal__footer :deep(.btn) {
    width: 100%;
  }
}
</style>
