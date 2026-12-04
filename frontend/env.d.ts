/// <reference types="vite/client" />

interface ImportMetaEnv {
  readonly VITE_KD1_URL: string
  readonly VITE_KD2_URL: string
  readonly VITE_KD3_URL: string
  readonly VITE_KD4_URL: string
  readonly VITE_KD5_URL: string
  /** Client ID OAuth Google (publik). Kosong = tombol Masuk dengan Google disembunyikan. */
  readonly VITE_GOOGLE_CLIENT_ID?: string
  /** Opsional. Default: <origin>/auth/google/callback. Harus sama dengan GOOGLE_REDIRECT_URI backend. */
  readonly VITE_GOOGLE_REDIRECT_URI?: string
}

interface ImportMeta {
  readonly env: ImportMetaEnv
}
