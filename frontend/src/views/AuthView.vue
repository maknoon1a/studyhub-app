<script setup lang="ts">
import { computed, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { LogIn, UserPlus } from 'lucide-vue-next'
import { useAuthStore } from '@/stores/auth'
import { useToast } from '@/composables/useToast'
import { parseApiError } from '@/utils/apiError'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppButton from '@/components/ui/AppButton.vue'
import LogoMark from '@/components/ui/LogoMark.vue'
import TextField from '@/components/ui/TextField.vue'

const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const toast = useToast()

const isRegister = computed(() => route.name === 'register')
const submitting = ref(false)
const errorMsg = ref('')

const form = reactive({
  username: '',
  displayName: '',
  password: '',
  confirmPassword: '',
})

watch(isRegister, () => {
  errorMsg.value = ''
  form.password = ''
  form.confirmPassword = ''
})

function switchMode(target: 'login' | 'register') {
  const redirect = route.query.redirect ? { redirect: String(route.query.redirect) } : undefined
  void router.replace({ name: target, query: redirect })
}

async function submit() {
  errorMsg.value = ''
  const username = form.username.trim().toLowerCase()
  if (!username) {
    errorMsg.value = 'Username is required.'
    return
  }
  if (isRegister.value && (username.length < 3 || username.length > 32 || /\s/.test(username))) {
    errorMsg.value = 'Username must be 3–32 characters with no spaces.'
    return
  }
  if (form.password.length < 6) {
    errorMsg.value = 'Password must be at least 6 characters.'
    return
  }
  if (isRegister.value && form.password !== form.confirmPassword) {
    errorMsg.value = 'Passwords do not match.'
    return
  }

  submitting.value = true
  try {
    if (isRegister.value) {
      await auth.register(username, form.displayName.trim() || username, form.password)
      toast.success('Account created. Add your courses from Settings to get started.')
    } else {
      await auth.login(username, form.password)
      toast.success('Welcome back!')
    }
    const redirect = typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/')
      ? route.query.redirect
      : '/'
    await router.replace(redirect)
  } catch (e) {
    errorMsg.value = parseApiError(e, isRegister.value ? 'Sign up failed.' : 'Sign in failed.').message
  } finally {
    submitting.value = false
  }
}
</script>

<template>
  <main class="auth-shell">
    <section class="panel auth-card" aria-labelledby="auth-heading">
      <div class="auth-card__brand">
        <LogoMark />
      </div>

      <div class="auth-tabs" role="tablist" aria-label="Authentication">
        <button
          type="button"
          role="tab"
          :aria-selected="!isRegister"
          class="auth-tab"
          :class="{ 'auth-tab--active': !isRegister }"
          @click="switchMode('login')"
        >
          Sign In
        </button>
        <button
          type="button"
          role="tab"
          :aria-selected="isRegister"
          class="auth-tab"
          :class="{ 'auth-tab--active': isRegister }"
          @click="switchMode('register')"
        >
          Sign Up
        </button>
      </div>

      <header class="auth-card__head">
        <h1 id="auth-heading" class="t-h3">
          {{ isRegister ? 'Create Account' : 'Sign in to Study Hub' }}
        </h1>
        <p class="t-body-sm t-secondary">
          {{
            isRegister
              ? 'Create your workspace and choose courses or built-in packs anytime.'
              : 'Pick up right where you left off.'
          }}
        </p>
      </header>

      <AppAlert v-if="errorMsg" tone="error" :title="isRegister ? 'Could not create account' : 'Sign in failed'">
        {{ errorMsg }}
      </AppAlert>

      <form class="auth-form" @submit.prevent="submit">
        <TextField
          v-model="form.username"
          label="Username"
          placeholder="e.g. alex"
          autocomplete="username"
          :helper="isRegister ? 'Minimum 3 characters, no spaces' : undefined"
          required
        />

        <TextField
          v-if="isRegister"
          v-model="form.displayName"
          label="Display name"
          placeholder="e.g. Alex"
          autocomplete="name"
          optional
        />

        <TextField
          v-model="form.password"
          label="Password"
          type="password"
          placeholder="At least 6 characters"
          :autocomplete="isRegister ? 'new-password' : 'current-password'"
          required
        />

        <TextField
          v-if="isRegister"
          v-model="form.confirmPassword"
          label="Confirm password"
          type="password"
          placeholder="Re-enter password"
          autocomplete="new-password"
          required
        />

        <AppButton
          type="submit"
          class="auth-submit"
          :icon="isRegister ? UserPlus : LogIn"
          :loading="submitting"
          :loading-text="isRegister ? 'Creating account…' : 'Signing in…'"
        >
          {{ isRegister ? 'Create Account' : 'Sign In' }}
        </AppButton>
      </form>
    </section>
  </main>
</template>

<style scoped>
.auth-shell {
  min-height: 100dvh;
  display: flex;
  align-items: center;
  justify-content: center;
  padding: var(--space-6) var(--space-4);
  background: var(--bg-page);
}
.auth-card {
  width: 100%;
  max-width: 420px;
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
  padding: var(--space-6);
}
.auth-card__brand {
  display: flex;
  justify-content: center;
}
.auth-tabs {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 4px;
  padding: 4px;
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.auth-tab {
  min-height: 38px;
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  font-size: 14px;
  font-weight: 600;
  color: var(--text-secondary);
  cursor: pointer;
}
.auth-tab--active {
  background: var(--bg-surface);
  color: var(--text-primary);
  box-shadow: var(--shadow-1);
}
.auth-card__head {
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.auth-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
.auth-submit {
  width: 100%;
  margin-top: var(--space-1);
}
</style>
