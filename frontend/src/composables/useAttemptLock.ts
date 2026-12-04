import { onBeforeUnmount, ref, toValue, watch, type MaybeRefOrGetter } from 'vue'

interface LockPayload {
  tabId: string
  at: number
}

const HEARTBEAT_MS = 3000
const STALE_MS = 9000

/**
 * Guards against two browser tabs editing the same in-progress attempt simultaneously.
 * Uses BroadcastChannel + localStorage heartbeat; releases lock cleanly on pagehide/beforeunload
 * so a normal browser refresh never triggers a false conflict.
 */
export function useAttemptLock(attemptIdSource: MaybeRefOrGetter<string>) {
  const tabId = `tab-${Math.random().toString(36).slice(2, 10)}-${Date.now()}`
  const conflictDetected = ref(false)
  const ownsLock = ref(true)

  let activeAttemptId = ''
  let storageKey = ''
  let channel: BroadcastChannel | null = null
  let timer: ReturnType<typeof setInterval> | null = null
  let listening = false

  function readLock(): LockPayload | null {
    if (!storageKey) return null
    try {
      const raw = localStorage.getItem(storageKey)
      return raw ? (JSON.parse(raw) as LockPayload) : null
    } catch {
      return null
    }
  }

  function writeLock() {
    if (!storageKey) return
    try {
      const payload: LockPayload = { tabId, at: Date.now() }
      localStorage.setItem(storageKey, JSON.stringify(payload))
    } catch {
      // ignore storage errors
    }
  }

  function checkInitialLock() {
    const existing = readLock()
    if (existing && existing.tabId !== tabId && Date.now() - existing.at < STALE_MS) {
      conflictDetected.value = true
      ownsLock.value = false
    } else {
      conflictDetected.value = false
      ownsLock.value = true
      writeLock()
    }
  }

  function claimLock() {
    ownsLock.value = true
    conflictDetected.value = false
    writeLock()
    channel?.postMessage({ type: 'claim', tabId })
  }

  function onStorage(event: StorageEvent) {
    if (!storageKey || event.key !== storageKey || !event.newValue) return
    try {
      const data = JSON.parse(event.newValue) as LockPayload
      if (data.tabId !== tabId) {
        conflictDetected.value = true
        ownsLock.value = false
      }
    } catch {
      // ignore
    }
  }

  function releaseLockStorage() {
    const existing = readLock()
    if (existing?.tabId === tabId && storageKey) {
      try {
        localStorage.removeItem(storageKey)
      } catch {
        // ignore
      }
    }
  }

  function onPageExit() {
    channel?.postMessage({ type: 'bye', tabId })
    releaseLockStorage()
  }

  function stop() {
    if (timer) {
      clearInterval(timer)
      timer = null
    }
    if (listening) {
      window.removeEventListener('storage', onStorage)
      window.removeEventListener('pagehide', onPageExit)
      window.removeEventListener('beforeunload', onPageExit)
      listening = false
    }
    if (channel) {
      try {
        channel.postMessage({ type: 'bye', tabId })
      } catch {
        // ignore
      }
      channel.close()
      channel = null
    }
    releaseLockStorage()
  }

  function start(attemptId: string) {
    stop()
    activeAttemptId = attemptId
    storageKey = `studyhub:attempt-lock:${attemptId}`
    checkInitialLock()

    window.addEventListener('storage', onStorage)
    window.addEventListener('pagehide', onPageExit)
    window.addEventListener('beforeunload', onPageExit)
    listening = true

    if (typeof BroadcastChannel !== 'undefined') {
      channel = new BroadcastChannel(`studyhub-attempt-${attemptId}`)
      channel.onmessage = (ev: MessageEvent<{ type: string; tabId: string }>) => {
        if (!ev.data || ev.data.tabId === tabId) return
        if (ev.data.type === 'hello') {
          if (ownsLock.value) {
            channel?.postMessage({ type: 'alive', tabId })
          }
          conflictDetected.value = true
        } else if (ev.data.type === 'alive' || ev.data.type === 'claim') {
          conflictDetected.value = true
          ownsLock.value = false
        } else if (ev.data.type === 'bye' && ownsLock.value) {
          conflictDetected.value = false
        }
      }
      channel.postMessage({ type: 'hello', tabId })
    }

    timer = setInterval(() => {
      if (ownsLock.value) writeLock()
    }, HEARTBEAT_MS)
  }

  watch(
    () => toValue(attemptIdSource),
    (id) => {
      if (id && id !== activeAttemptId) start(id)
    },
    { immediate: true },
  )

  onBeforeUnmount(stop)

  return {
    tabId,
    conflictDetected,
    ownsLock,
    claimLock,
    stop,
  }
}
