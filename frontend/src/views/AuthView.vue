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
    errorMsg.value = 'Username wajib diisi.'
    return
  }
  if (isRegister.value && !/^[a-z0-9._-]{3,32}$/.test(username)) {
    errorMsg.value = 'Username harus 3–32 karakter (huruf kecil, angka, titik, garis bawah, atau strip).'
    return
  }
  if (form.password.length < 6) {
    errorMsg.value = 'Password minimal 6 karakter.'
    return
  }
  if (isRegister.value && form.password !== form.confirmPassword) {
    errorMsg.value = 'Konfirmasi password tidak cocok.'
    return
  }

  submitting.value = true
  try {
    if (isRegister.value) {
      await auth.register(username, form.displayName.trim() || username, form.password)
      toast.success('Akun berhasil dibuat. Semua paket latihan siap digunakan.')
    } else {
      await auth.login(username, form.password)
      toast.success('Selamat datang kembali!')
    }
    const redirect = typeof route.query.redirect === 'string' && route.query.redirect.startsWith('/')
      ? route.query.redirect
      : '/'
    await router.replace(redirect)
  } catch (e) {
    errorMsg.value = parseApiError(e, isRegister.value ? 'Pendaftaran gagal.' : 'Login gagal.').message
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

      <div class="auth-tabs" role="tablist" aria-label="Autentikasi">
        <button
          type="button"
          role="tab"
          :aria-selected="!isRegister"
          class="auth-tab"
          :class="{ 'auth-tab--active': !isRegister }"
          @click="switchMode('login')"
        >
          Masuk
        </button>
        <button
          type="button"
          role="tab"
          :aria-selected="isRegister"
          class="auth-tab"
          :class="{ 'auth-tab--active': isRegister }"
          @click="switchMode('register')"
        >
          Daftar Akun
        </button>
      </div>

      <header class="auth-card__head">
        <h1 id="auth-heading" class="t-h3">
          {{ isRegister ? 'Buat Akun Baru' : 'Masuk ke Study Hub' }}
        </h1>
        <p class="t-body-sm t-secondary">
          {{
            isRegister
              ? 'Username unik untuk menyimpan seluruh paket soal & progres latihanmu.'
              : 'Lanjutkan latihan soal dan progres belajarmu.'
          }}
        </p>
      </header>

      <AppAlert v-if="errorMsg" tone="error" :title="isRegister ? 'Gagal mendaftar' : 'Gagal masuk'">
        {{ errorMsg }}
      </AppAlert>

      <form class="auth-form" @submit.prevent="submit">
        <TextField
          v-model="form.username"
          label="Username"
          placeholder="cth. alwfi"
          autocomplete="username"
          :hint="isRegister ? '3–32 karakter unik: huruf kecil, angka, titik, _ atau -' : undefined"
          required
        />

        <TextField
          v-if="isRegister"
          v-model="form.displayName"
          label="Nama tampilan (opsional)"
          placeholder="cth. Alwfi"
          autocomplete="name"
        />

        <TextField
          v-model="form.password"
          label="Password"
          type="password"
          placeholder="Minimal 6 karakter"
          :autocomplete="isRegister ? 'new-password' : 'current-password'"
          required
        />

        <TextField
          v-if="isRegister"
          v-model="form.confirmPassword"
          label="Ulangi password"
          type="password"
          placeholder="Ketik ulang password"
          autocomplete="new-password"
          required
        />

        <AppButton
          type="submit"
          class="auth-submit"
          :icon="isRegister ? UserPlus : LogIn"
          :loading="submitting"
          :loading-text="isRegister ? 'Menyiapkan akun & paket soal…' : 'Memeriksa…'"
        >
          {{ isRegister ? 'Daftar & Mulai Belajar' : 'Masuk' }}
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
