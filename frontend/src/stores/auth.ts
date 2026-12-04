import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { AUTH_TOKEN_KEY } from '@/api/client'
import { studyHubApi, type AuthUser } from '@/api/studyHub'
import { useCoursesStore } from './courses'

export const useAuthStore = defineStore('auth', () => {
  const token = ref<string | null>(readStoredToken())
  const user = ref<AuthUser | null>(null)
  const initialized = ref(false)
  const loading = ref(false)

  const isAuthenticated = computed(() => Boolean(token.value && user.value))

  function readStoredToken(): string | null {
    try {
      return localStorage.getItem(AUTH_TOKEN_KEY)
    } catch {
      return null
    }
  }

  function setToken(next: string | null) {
    token.value = next
    try {
      if (next) localStorage.setItem(AUTH_TOKEN_KEY, next)
      else localStorage.removeItem(AUTH_TOKEN_KEY)
    } catch {
      // ignore storage errors
    }
  }

  function clearSession() {
    setToken(null)
    user.value = null
    useCoursesStore().reset()
  }

  async function bootstrap() {
    if (initialized.value) return
    loading.value = true
    try {
      if (!token.value) {
        user.value = null
        return
      }
      user.value = await studyHubApi.me()
      await useCoursesStore().load()
    } catch {
      clearSession()
    } finally {
      initialized.value = true
      loading.value = false
    }
  }

  async function login(username: string, password: string) {
    const res = await studyHubApi.login({ username, password })
    setToken(res.token)
    user.value = res.user
    initialized.value = true
    await useCoursesStore().load(true)
    return res.user
  }

  async function register(username: string, displayName: string, password: string) {
    const res = await studyHubApi.register({ username, displayName, password })
    setToken(res.token)
    user.value = res.user
    initialized.value = true
    await useCoursesStore().load(true)
    return res.user
  }

  async function logout() {
    try {
      if (token.value) await studyHubApi.logout()
    } catch {
      // ignore network error on stateless logout
    } finally {
      clearSession()
      initialized.value = true
    }
  }

  return {
    token,
    user,
    initialized,
    loading,
    isAuthenticated,
    bootstrap,
    login,
    register,
    logout,
    clearSession,
  }
})
