import { reactive } from 'vue'

export type ToastTone = 'success' | 'error'

export interface ToastItem {
  id: number
  tone: ToastTone
  message: string
}

const DURATION_MS = 5000

const state = reactive<{ items: ToastItem[] }>({ items: [] })
const timers = new Map<number, ReturnType<typeof setTimeout>>()
let nextId = 1

function dismiss(id: number) {
  const timer = timers.get(id)
  if (timer) clearTimeout(timer)
  timers.delete(id)
  state.items = state.items.filter((item) => item.id !== id)
}

function schedule(id: number) {
  timers.set(
    id,
    setTimeout(() => dismiss(id), DURATION_MS),
  )
}

function show(tone: ToastTone, message: string) {
  const id = nextId++
  state.items.push({ id, tone, message })
  schedule(id)
}

// Timer berhenti saat toast disorot atau difokus, supaya pesan tidak hilang ketika sedang dibaca.
function pause(id: number) {
  const timer = timers.get(id)
  if (timer) clearTimeout(timer)
  timers.delete(id)
}

function resume(id: number) {
  if (!timers.has(id) && state.items.some((item) => item.id === id)) schedule(id)
}

export function useToast() {
  return {
    state,
    success: (message: string) => show('success', message),
    error: (message: string) => show('error', message),
    dismiss,
    pause,
    resume,
  }
}
