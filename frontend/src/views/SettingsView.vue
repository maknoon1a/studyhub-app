<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import {
  BookOpen,
  CalendarClock,
  DatabaseBackup,
  Download,
  Eye,
  EyeOff,
  Pencil,
  Plus,
  RotateCcw,
  Save,
  Trash2,
  Upload,
  X,
} from 'lucide-vue-next'
import type { CourseConfig } from '@/config/courses.config'
import { studyHubApi, type ExamDateItem } from '@/api/studyHub'
import { useCoursesStore } from '@/stores/courses'
import { useToast } from '@/composables/useToast'
import { parseApiError } from '@/utils/apiError'
import { tanggal } from '@/utils/format'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppModal from '@/components/ui/AppModal.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import SelectField from '@/components/ui/SelectField.vue'
import TextField from '@/components/ui/TextField.vue'

const toast = useToast()
const coursesStore = useCoursesStore()

const loading = ref(true)
const exporting = ref(false)
const restoring = ref(false)
const resetting = ref(false)
const savingDates = ref(false)

// Course Management (Add / Edit / Activate-Deactivate — NO DELETE)
const courseModalOpen = ref(false)
const savingCourse = ref(false)
const togglingCourseId = ref<string | null>(null)
const editingCourseId = ref<string | null>(null)
const courseFormError = ref('')
const courseForm = reactive({
  code: '',
  name: '',
  sections: [
    { id: 'latihan-scele', label: 'Latihan SCELE' },
    { id: 'latihan-slide', label: 'Latihan Slide' },
  ] as { id: string; label: string }[],
})
const newSectionLabel = ref('')

function slugifySection(label: string): string {
  return label
    .trim()
    .toLowerCase()
    .replace(/[^a-z0-9]+/g, '-')
    .replace(/^-+|-+$/g, '')
}

function openCreateCourse() {
  editingCourseId.value = null
  courseFormError.value = ''
  courseForm.code = ''
  courseForm.name = ''
  courseForm.sections = [
    { id: 'latihan-scele', label: 'Latihan SCELE' },
    { id: 'latihan-slide', label: 'Latihan Slide' },
  ]
  newSectionLabel.value = ''
  courseModalOpen.value = true
}

function openEditCourse(c: CourseConfig) {
  editingCourseId.value = c.id
  courseFormError.value = ''
  courseForm.code = c.code
  courseForm.name = c.name
  courseForm.sections = c.sections.map((s) => ({ id: s.id, label: s.label }))
  newSectionLabel.value = ''
  courseModalOpen.value = true
}

function addSectionDraft() {
  const label = newSectionLabel.value.trim()
  if (!label) return
  const id = slugifySection(label)
  if (!id) return
  if (courseForm.sections.some((s) => s.id === id)) {
    courseFormError.value = `Bagian "${label}" sudah ada.`
    return
  }
  courseFormError.value = ''
  courseForm.sections.push({ id, label })
  newSectionLabel.value = ''
}

function removeSectionDraft(id: string) {
  if (courseForm.sections.length <= 1) {
    courseFormError.value = 'Minimal harus ada 1 bagian subsidebar.'
    return
  }
  courseForm.sections = courseForm.sections.filter((s) => s.id !== id)
}

async function saveCourse() {
  courseFormError.value = ''
  const code = courseForm.code.trim().toUpperCase()
  const name = courseForm.name.trim()
  if (!code || !name) {
    courseFormError.value = 'Kode dan nama mata kuliah wajib diisi.'
    return
  }
  const sections = courseForm.sections
    .map((s) => ({ id: s.id.trim() || slugifySection(s.label), label: s.label.trim() }))
    .filter((s) => s.id && s.label)
  if (!sections.length) {
    courseFormError.value = 'Minimal harus ada 1 bagian subsidebar.'
    return
  }

  savingCourse.value = true
  try {
    if (editingCourseId.value) {
      await coursesStore.updateCourse(editingCourseId.value, { code, name, sections })
      toast.success(`Mata kuliah ${code} diperbarui.`)
    } else {
      await coursesStore.createCourse({ code, name, sections })
      toast.success(`Mata kuliah ${code} ditambahkan.`)
    }
    courseModalOpen.value = false
  } catch (e) {
    courseFormError.value = parseApiError(e, 'Gagal menyimpan mata kuliah.').message
  } finally {
    savingCourse.value = false
  }
}

async function toggleCourseActive(c: CourseConfig) {
  if (togglingCourseId.value) return
  togglingCourseId.value = c.id
  try {
    const updated = await coursesStore.setCourseActive(c.id, !c.active)
    toast.success(
      updated.active
        ? `${updated.code} diaktifkan kembali di sidebar.`
        : `${updated.code} dinonaktifkan dari sidebar (soal tetap tersimpan).`,
    )
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal mengubah status mata kuliah.').message)
  } finally {
    togglingCourseId.value = null
  }
}

// Exam dates
const examDates = ref<ExamDateItem[]>([])
const newExam = reactive({
  course: '',
  section: '',
  label: '',
  date: '',
})

const courseOptions = computed(() =>
  coursesStore.allCourses.map((c) => ({ value: c.code, label: c.code })),
)

const selectedExamCourse = computed(
  () => coursesStore.findCourse(newExam.course) ?? coursesStore.allCourses[0],
)

const sectionOptions = computed(() =>
  (selectedExamCourse.value?.sections ?? []).map((s) => ({ value: s.id, label: s.label })),
)

watch(
  () => coursesStore.allCourses,
  (list) => {
    if (!newExam.course && list.length > 0) {
      newExam.course = list[0]!.code
      newExam.section = list[0]!.sections[0]?.id ?? 'latihan-scele'
    }
  },
  { immediate: true },
)

watch(
  () => newExam.course,
  () => {
    const secs = selectedExamCourse.value?.sections ?? []
    if (secs.length && !secs.some((s) => s.id === newExam.section)) {
      newExam.section = secs[0]!.id
    }
  },
)

const restoreInputRef = ref<HTMLInputElement | null>(null)
const pendingBackup = ref<Record<string, unknown> | null>(null)
const pendingBackupSummary = ref<{
  filename: string
  packages: number
  attempts: number
  assets: number
} | null>(null)
const restoreModalOpen = ref(false)
const restoreError = ref('')

const resetModalOpen = ref(false)

async function loadPrefs() {
  loading.value = true
  try {
    const [, prefs] = await Promise.all([
      coursesStore.load(),
      studyHubApi.listPreferences(),
    ])
    const raw = prefs.exam_dates
    if (Array.isArray(raw)) {
      examDates.value = raw
        .filter((x): x is ExamDateItem => !!x && typeof x === 'object' && typeof (x as ExamDateItem).date === 'string')
        .sort((a, b) => a.date.localeCompare(b.date))
    } else {
      examDates.value = []
    }
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal memuat pengaturan.').message)
  } finally {
    loading.value = false
  }
}

onMounted(loadPrefs)

function addExamDate() {
  if (!newExam.date || !newExam.course) return
  const secLabel = coursesStore.sectionLabel(newExam.course, newExam.section)
  const label = newExam.label.trim() || `${secLabel} ${newExam.course}`
  examDates.value = [
    ...examDates.value,
    {
      id: `exam-${Date.now().toString(36)}`,
      course: newExam.course,
      section: newExam.section || 'latihan-scele',
      label,
      date: newExam.date,
    },
  ].sort((a, b) => a.date.localeCompare(b.date))
  newExam.label = ''
  newExam.date = ''
}

function removeExamDate(id: string) {
  examDates.value = examDates.value.filter((d) => d.id !== id)
}

async function saveExamDates() {
  savingDates.value = true
  try {
    await studyHubApi.putPreference('exam_dates', examDates.value)
    toast.success('Jadwal hitung mundur ujian tersimpan.')
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal menyimpan tanggal ujian.').message)
  } finally {
    savingDates.value = false
  }
}

async function downloadBackup() {
  exporting.value = true
  try {
    const envelope = await studyHubApi.exportBackup()
    const json = JSON.stringify(envelope, null, 2)
    const blob = new Blob([json], { type: 'application/json;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const datePart = new Date().toISOString().slice(0, 10)
    const link = document.createElement('a')
    link.href = url
    link.download = `study-hub-backup-${datePart}.json`
    document.body.appendChild(link)
    link.click()
    document.body.removeChild(link)
    URL.revokeObjectURL(url)
    toast.success('File backup JSON berhasil diunduh.')
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal mengekspor backup.').message)
  } finally {
    exporting.value = false
  }
}

function onRestoreFileChange(event: Event) {
  const input = event.target as HTMLInputElement
  const file = input.files?.[0]
  input.value = ''
  if (!file) return
  restoreError.value = ''

  const reader = new FileReader()
  reader.onload = () => {
    try {
      const parsed = JSON.parse(String(reader.result ?? '')) as Record<string, unknown>
      if (!parsed || typeof parsed !== 'object' || Array.isArray(parsed)) {
        throw new Error('Isi file bukan objek JSON backup yang valid.')
      }
      if (!Array.isArray(parsed.packages)) {
        throw new Error('File tidak memiliki field "packages".')
      }
      pendingBackup.value = parsed
      pendingBackupSummary.value = {
        filename: file.name,
        packages: parsed.packages.length,
        attempts: Array.isArray(parsed.attempts) ? parsed.attempts.length : 0,
        assets: Array.isArray(parsed.assets) ? parsed.assets.length : 0,
      }
      restoreModalOpen.value = true
    } catch (e) {
      restoreError.value = e instanceof Error ? e.message : 'File backup tidak dapat dibaca.'
    }
  }
  reader.readAsText(file, 'utf-8')
}

async function confirmRestore() {
  if (!pendingBackup.value || restoring.value) return
  restoring.value = true
  try {
    const res = await studyHubApi.restoreBackup(pendingBackup.value)
    restoreModalOpen.value = false
    pendingBackup.value = null
    await coursesStore.load(true)
    toast.success(
      `Restore selesai: ${res.packages} paket, ${res.attempts} attempt, ${res.assets} aset.`,
    )
    await loadPrefs()
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal melakukan restore backup.').message)
  } finally {
    restoring.value = false
  }
}

function clearLocalDraftStorage() {
  try {
    const toRemove: string[] = []
    for (let i = 0; i < localStorage.length; i++) {
      const k = localStorage.key(i)
      if (k?.startsWith('studyhub:draft:') || k?.startsWith('studyhub:lock:')) toRemove.push(k)
    }
    for (const k of toRemove) localStorage.removeItem(k)
  } catch {
    // ignore storage access issues
  }
}

async function confirmResetSeed() {
  if (resetting.value) return
  resetting.value = true
  try {
    await studyHubApi.resetSeed()
    clearLocalDraftStorage()
    await coursesStore.load(true)
    resetModalOpen.value = false
    toast.success('Data akun berhasil dikembalikan ke data bawaan.')
    await loadPrefs()
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal mereset data akun.').message)
  } finally {
    resetting.value = false
  }
}
</script>

<template>
  <PageHeader title="Pengaturan" />

  <LoadingState v-if="loading" label="Memuat…" />

  <div v-else class="stack">
    <!-- Course Management (Add / Edit / Activate-Deactivate — NO DELETE) -->
    <section class="panel card" aria-labelledby="courses-heading">
      <div class="card__head">
        <div>
          <h2 id="courses-heading" class="t-h4">
            <BookOpen :size="18" :stroke-width="1.75" aria-hidden="true" />
            Mata Kuliah
          </h2>
          <p class="t-body-sm t-secondary">
            Tambah, ubah, atau nonaktifkan mata kuliah di sidebar. Soal pada matkul nonaktif tetap tersimpan aman.
          </p>
        </div>
        <AppButton size="sm" :icon="Plus" @click="openCreateCourse">
          Tambah Matkul
        </AppButton>
      </div>

      <ul class="course-list">
        <li
          v-for="c in coursesStore.allCourses"
          :key="c.id"
          class="course-row"
          :class="{ 'course-row--inactive': !c.active }"
        >
          <div class="course-row__main">
            <div class="course-row__top">
              <strong>{{ c.code }}</strong>
              <AppBadge :tone="c.active ? 'success' : 'neutral'" :label="c.active ? 'Aktif' : 'Nonaktif'" />
            </div>
            <p class="t-body-sm t-secondary">{{ c.name }}</p>
            <div class="course-row__secs">
              <AppBadge v-for="s in c.sections" :key="s.id" tone="outline" :label="s.label" />
            </div>
          </div>

          <div class="course-row__actions">
            <AppButton size="sm" variant="secondary" :icon="Pencil" @click="openEditCourse(c)">
              Edit
            </AppButton>
            <AppButton
              size="sm"
              :variant="c.active ? 'secondary' : 'primary'"
              :icon="c.active ? EyeOff : Eye"
              :loading="togglingCourseId === c.id"
              @click="toggleCourseActive(c)"
            >
              {{ c.active ? 'Nonaktifkan' : 'Aktifkan' }}
            </AppButton>
          </div>
        </li>
      </ul>
    </section>

    <!-- Backup & Restore -->
    <section class="panel card" aria-labelledby="backup-heading">
      <div class="card__head">
        <div>
          <h2 id="backup-heading" class="t-h4">
            <DatabaseBackup :size="18" :stroke-width="1.75" aria-hidden="true" />
            Backup &amp; Restore
          </h2>
          <p class="t-body-sm t-secondary">
            Ekspor atau pulihkan seluruh data akun ini dalam 1 file JSON.
          </p>
        </div>
      </div>

      <AppAlert v-if="restoreError" tone="error" title="File backup tidak valid">
        {{ restoreError }}
      </AppAlert>

      <div class="backup-actions">
        <AppButton
          :icon="Download"
          :loading="exporting"
          loading-text="Menyiapkan…"
          @click="downloadBackup"
        >
          Download Backup
        </AppButton>

        <input
          ref="restoreInputRef"
          type="file"
          accept=".json,application/json"
          class="visually-hidden"
          @change="onRestoreFileChange"
        />
        <AppButton variant="secondary" :icon="Upload" @click="restoreInputRef?.click()">
          Restore JSON
        </AppButton>
      </div>
    </section>

    <!-- Exam Countdown Dates -->
    <section class="panel card" aria-labelledby="dates-heading">
      <div class="card__head">
        <h2 id="dates-heading" class="t-h4">
          <CalendarClock :size="18" :stroke-width="1.75" aria-hidden="true" />
          Tanggal Ujian
        </h2>
        <AppButton
          size="sm"
          :icon="Save"
          :loading="savingDates"
          loading-text="Menyimpan…"
          @click="saveExamDates"
        >
          Simpan
        </AppButton>
      </div>

      <div class="exam-form">
        <SelectField v-model="newExam.course" label="Mata kuliah" :options="courseOptions" />
        <SelectField v-model="newExam.section" label="Bagian" :options="sectionOptions" />
        <TextField v-model="newExam.label" label="Label (opsional)" placeholder="cth. UAS JARKOMDAT" />
        <TextField v-model="newExam.date" label="Tanggal" type="date" />
        <AppButton variant="secondary" :icon="Plus" :disabled="!newExam.date" @click="addExamDate">
          Tambah
        </AppButton>
      </div>

      <p v-if="examDates.length === 0" class="t-body-sm t-secondary">
        Belum ada jadwal.
      </p>
      <ul v-else class="date-list">
        <li v-for="item in examDates" :key="item.id" class="date-item">
          <div class="date-item__info">
            <AppBadge
              tone="outline"
              :label="`${item.course} · ${coursesStore.sectionLabel(item.course, item.section)}`"
            />
            <strong>{{ item.label }}</strong>
            <span class="t-body-sm t-secondary">· {{ tanggal(`${item.date}T00:00:00`) }}</span>
          </div>
          <button
            type="button"
            class="del-btn"
            :aria-label="`Hapus ${item.label}`"
            @click="removeExamDate(item.id)"
          >
            <Trash2 :size="16" :stroke-width="1.75" />
          </button>
        </li>
      </ul>
    </section>

    <!-- Reset to Default Seed Data -->
    <section class="panel card danger-card" aria-labelledby="reset-heading">
      <h2 id="reset-heading" class="t-h4">
        <RotateCcw :size="18" :stroke-width="1.75" aria-hidden="true" />
        Reset Data Akun
      </h2>
      <p class="t-body-sm t-secondary">
        Kembalikan mata kuliah, paket soal, dan riwayat latihan akun ini ke data bawaan awal.
      </p>
      <div>
        <AppButton variant="destructive" :icon="RotateCcw" @click="resetModalOpen = true">
          Reset ke Data Bawaan
        </AppButton>
      </div>
    </section>
  </div>

  <!-- Add / Edit Course Modal -->
  <AppModal
    v-model:open="courseModalOpen"
    :title="editingCourseId ? 'Edit Mata Kuliah' : 'Tambah Mata Kuliah'"
    :busy="savingCourse"
  >
    <div class="course-modal">
      <AppAlert v-if="courseFormError" tone="error" title="Periksa isian">
        {{ courseFormError }}
      </AppAlert>

      <TextField
        v-model="courseForm.code"
        label="Kode mata kuliah"
        placeholder="cth. BASDAT"
        hint="2–24 karakter huruf/angka (otomatis huruf kapital)"
        required
      />
      <TextField
        v-model="courseForm.name"
        label="Nama lengkap"
        placeholder="cth. Basis Data Lanjut"
        required
      />

      <div class="sec-editor">
        <label class="sec-editor__label">Subsidebar / Bagian Latihan</label>
        <ul class="sec-chips">
          <li v-for="s in courseForm.sections" :key="s.id" class="sec-chip">
            <span>{{ s.label }}</span>
            <button
              type="button"
              class="sec-chip__x"
              :aria-label="`Hapus bagian ${s.label}`"
              @click="removeSectionDraft(s.id)"
            >
              <X :size="13" :stroke-width="2" />
            </button>
          </li>
        </ul>
        <div class="sec-add">
          <TextField
            v-model="newSectionLabel"
            label="Tambah bagian baru"
            placeholder="cth. Worksheet atau Latihan Kuis"
            @keydown.enter.prevent="addSectionDraft"
          />
          <AppButton size="sm" variant="secondary" :icon="Plus" @click="addSectionDraft">
            Tambah
          </AppButton>
        </div>
      </div>
    </div>

    <template #footer>
      <AppButton variant="secondary" :disabled="savingCourse" @click="courseModalOpen = false">
        Batal
      </AppButton>
      <AppButton :loading="savingCourse" loading-text="Menyimpan…" @click="saveCourse">
        Simpan
      </AppButton>
    </template>
  </AppModal>

  <!-- Restore Confirmation Modal -->
  <AppModal
    v-model:open="restoreModalOpen"
    title="Pulihkan backup?"
    description="Data akun saat ini akan diganti dengan isi file berikut."
    :busy="restoring"
  >
    <dl v-if="pendingBackupSummary" class="restore-meta">
      <div><dt>File</dt><dd>{{ pendingBackupSummary.filename }}</dd></div>
      <div><dt>Paket</dt><dd>{{ pendingBackupSummary.packages }}</dd></div>
      <div><dt>Attempt</dt><dd>{{ pendingBackupSummary.attempts }}</dd></div>
      <div><dt>Aset</dt><dd>{{ pendingBackupSummary.assets }}</dd></div>
    </dl>
    <template #footer>
      <AppButton variant="secondary" :disabled="restoring" @click="restoreModalOpen = false">
        Batal
      </AppButton>
      <AppButton :loading="restoring" loading-text="Memulihkan…" @click="confirmRestore">
        Pulihkan
      </AppButton>
    </template>
  </AppModal>

  <!-- Reset Seed Confirmation Modal -->
  <AppModal
    v-model:open="resetModalOpen"
    title="Reset ke data bawaan?"
    description="Semua perubahan dan riwayat latihan di akun ini akan diganti ulang dengan data bawaan awal."
    :busy="resetting"
  >
    <template #footer>
      <AppButton variant="secondary" :disabled="resetting" @click="resetModalOpen = false">
        Batal
      </AppButton>
      <AppButton
        variant="destructive"
        :loading="resetting"
        loading-text="Mereset…"
        @click="confirmResetSeed"
      >
        Reset
      </AppButton>
    </template>
  </AppModal>
</template>

<style scoped>
.stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-5);
}
.card {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
  padding: var(--space-6);
}
.card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
}
.card h2 {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  margin-bottom: 4px;
}
.course-list {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 0;
  list-style: none;
}
.course-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-3) 0;
  border-top: 1px solid var(--divider);
}
.course-row:first-child {
  border-top: 0;
  padding-top: 0;
}
.course-row--inactive {
  opacity: 0.72;
}
.course-row__main {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  flex: 1 1 260px;
}
.course-row__top {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  font-size: 15px;
}
.course-row__secs {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin-top: 2px;
}
.course-row__actions {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex: none;
}
.course-modal {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
.sec-editor {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
}
.sec-editor__label {
  font-size: 13px;
  font-weight: 600;
  color: var(--text-primary);
}
.sec-chips {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
  margin: 0;
  padding: 0;
  list-style: none;
}
.sec-chip {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  padding: 4px 10px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-full);
  background: var(--bg-page);
  font-size: 13px;
  font-weight: 600;
}
.sec-chip__x {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  padding: 2px;
  border: 0;
  border-radius: var(--radius-full);
  background: transparent;
  color: var(--text-secondary);
  cursor: pointer;
}
.sec-chip__x:hover {
  color: var(--error);
  background: var(--error-subtle);
}
.sec-add {
  display: grid;
  grid-template-columns: minmax(0, 1fr) auto;
  align-items: end;
  gap: var(--space-2);
}
.backup-actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
}
.exam-form {
  display: grid;
  grid-template-columns: 1.2fr 1fr 1.2fr 0.9fr auto;
  align-items: end;
  gap: var(--space-3);
  padding: var(--space-4);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.date-list {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 0;
  list-style: none;
}
.date-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-3) 0;
  border-top: 1px solid var(--divider);
}
.date-item:first-child {
  border-top: 0;
  padding-top: 0;
}
.date-item__info {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
  font-size: 14px;
}
.del-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--error);
}
.del-btn:hover {
  background: var(--error-subtle);
}
.danger-card {
  border-color: var(--warning);
}
.restore-meta {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-2) var(--space-4);
  margin: 0;
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  font-size: 14px;
}
.restore-meta dt {
  font-size: 12px;
  color: var(--text-secondary);
}
.restore-meta dd {
  margin: 0;
  font-weight: 700;
  overflow-wrap: anywhere;
}
@media (max-width: 960px) {
  .exam-form {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 640px) {
  .card {
    padding: var(--space-4);
  }
  .exam-form {
    grid-template-columns: minmax(0, 1fr);
  }
  .backup-actions :deep(.btn) {
    width: 100%;
  }
}
</style>
