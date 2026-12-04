<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  BookOpen,
  CalendarClock,
  Check,
  DatabaseBackup,
  Download,
  Eye,
  EyeOff,
  PackagePlus,
  Pencil,
  Plus,
  RotateCcw,
  Save,
  Sparkles,
  Trash2,
  Upload,
  X,
} from 'lucide-vue-next'
import type { CourseConfig } from '@/config/courses.config'
import {
  studyHubApi,
  type BuiltinCourseCatalogItem,
  type ExamDateItem,
} from '@/api/studyHub'
import { useAuthStore } from '@/stores/auth'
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

const route = useRoute()
const router = useRouter()
const toast = useToast()
const auth = useAuthStore()
const coursesStore = useCoursesStore()
const isOwner = computed(() => Boolean(auth.user?.owner))
const syncCourseToBuiltin = ref(false)
const removingBuiltinCode = ref<string | null>(null)

const loading = ref(true)
const exporting = ref(false)
const restoring = ref(false)
const resetting = ref(false)
const savingDates = ref(false)

// Course Management (Add / Edit / Activate-Deactivate / Delete enrolled) + Built-in Catalog
const courseModalOpen = ref(false)
const courseModalTab = ref<'builtin' | 'custom'>('builtin')
const builtinCatalog = ref<BuiltinCourseCatalogItem[]>([])
const installingBuiltin = ref<string | null>(null)
const savingCourse = ref(false)
const togglingCourseId = ref<string | null>(null)
const deleteCourseTarget = ref<CourseConfig | null>(null)
const deleteCourseModalOpen = ref(false)
const deletingCourse = ref(false)
const editingCourseId = ref<string | null>(null)
const courseFormError = ref('')
const courseForm = reactive({
  code: '',
  name: '',
  sections: [
    { id: 'practice', label: 'Practice' },
    { id: 'review', label: 'Review' },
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

function openCreateCourse(tab: 'builtin' | 'custom' = 'builtin') {
  editingCourseId.value = null
  courseModalTab.value = tab
  syncCourseToBuiltin.value = false
  courseFormError.value = ''
  courseForm.code = ''
  courseForm.name = ''
  courseForm.sections = [
    { id: 'practice', label: 'Practice' },
    { id: 'review', label: 'Review' },
  ]
  newSectionLabel.value = ''
  courseModalOpen.value = true
}

function openEditCourse(c: CourseConfig) {
  editingCourseId.value = c.id
  courseModalTab.value = 'custom'
  syncCourseToBuiltin.value = Boolean(c.inBuiltin)
  courseFormError.value = ''
  courseForm.code = c.code
  courseForm.name = c.name
  courseForm.sections = c.sections.map((s) => ({ id: s.id, label: s.label }))
  newSectionLabel.value = ''
  courseModalOpen.value = true
}

async function removeCourseFromBuiltin(c: CourseConfig) {
  if (removingBuiltinCode.value) return
  removingBuiltinCode.value = c.code
  try {
    await studyHubApi.removeBuiltinCourse(c.code)
    await Promise.all([coursesStore.load(true), refreshBuiltins()])
    toast.success(`Removed ${c.code} from the built-in catalog. Your personal data was kept.`)
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to remove course from the built-in catalog.').message)
  } finally {
    removingBuiltinCode.value = null
  }
}

function askDeleteCourse(c: CourseConfig) {
  deleteCourseTarget.value = c
  deleteCourseModalOpen.value = true
}

async function confirmDeleteCourse() {
  const target = deleteCourseTarget.value
  if (!target || deletingCourse.value) return
  deletingCourse.value = true
  try {
    await coursesStore.deleteCourse(target.id)
    await refreshBuiltins()
    deleteCourseModalOpen.value = false
    deleteCourseTarget.value = null
    toast.success(`Removed ${target.code} from your account. Built-in packages remain untouched.`)
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to delete course.').message)
  } finally {
    deletingCourse.value = false
  }
}

async function refreshBuiltins() {
  try {
    builtinCatalog.value = await studyHubApi.listBuiltinCourses()
  } catch {
    // non-fatal
  }
}

async function installBuiltins(codes?: string[]) {
  const key = codes && codes.length === 1 ? codes[0]! : '__ALL__'
  if (installingBuiltin.value) return
  installingBuiltin.value = key
  try {
    const res = await studyHubApi.installBuiltins(codes)
    await Promise.all([coursesStore.load(true), refreshBuiltins()])
    const parts: string[] = []
    if (res.coursesAdded > 0) parts.push(`${res.coursesAdded} course${res.coursesAdded > 1 ? 's' : ''} added`)
    if (res.coursesActivated > 0) parts.push(`${res.coursesActivated} reactivated`)
    if (res.packagesAdded > 0) parts.push(`${res.packagesAdded} package${res.packagesAdded > 1 ? 's' : ''} synced`)
    toast.success(parts.length ? `${parts.join(' · ')}.` : 'All built-in packages are already up to date.')
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to install built-in packages.').message)
  } finally {
    installingBuiltin.value = null
  }
}

function addSectionDraft() {
  const label = newSectionLabel.value.trim()
  if (!label) return
  const id = slugifySection(label)
  if (!id) return
  if (courseForm.sections.some((s) => s.id === id)) {
    courseFormError.value = `Section "${label}" already exists.`
    return
  }
  courseFormError.value = ''
  courseForm.sections.push({ id, label })
  newSectionLabel.value = ''
}

function removeSectionDraft(id: string) {
  if (courseForm.sections.length <= 1) {
    courseFormError.value = 'At least 1 sidebar section is required.'
    return
  }
  courseForm.sections = courseForm.sections.filter((s) => s.id !== id)
}

async function saveCourse() {
  courseFormError.value = ''
  const code = courseForm.code.trim().toUpperCase()
  const name = courseForm.name.trim()
  if (!code || !name) {
    courseFormError.value = 'Course code and full name are required.'
    return
  }
  const sections = courseForm.sections
    .map((s) => ({ id: s.id.trim() || slugifySection(s.label), label: s.label.trim() }))
    .filter((s) => s.id && s.label)
  if (!sections.length) {
    courseFormError.value = 'At least 1 sidebar section is required.'
    return
  }

  savingCourse.value = true
  try {
    const syncBuiltin = isOwner.value && syncCourseToBuiltin.value
    if (editingCourseId.value) {
      await coursesStore.updateCourse(editingCourseId.value, {
        code,
        name,
        sections,
        syncToBuiltin: syncBuiltin,
      })
      toast.success(
        syncBuiltin
          ? `Course ${code} updated (including built-in catalog).`
          : `Course ${code} updated.`,
      )
    } else {
      await coursesStore.createCourse({ code, name, sections, syncToBuiltin: syncBuiltin })
      toast.success(
        syncBuiltin
          ? `Course ${code} created and added to the built-in catalog.`
          : `Course ${code} created.`,
      )
    }
    if (syncBuiltin) await refreshBuiltins()
    courseModalOpen.value = false
  } catch (e) {
    courseFormError.value = parseApiError(e, 'Failed to save course.').message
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
        ? `${updated.code} is now visible in your sidebar.`
        : `${updated.code} hidden from sidebar (your packages and attempts are preserved).`,
    )
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to update course visibility.').message)
  } finally {
    togglingCourseId.value = null
  }
}

// Exam dates
const examTypeOptions = [
  { value: 'Final Exam', label: 'Final Exam (UAS)' },
  { value: 'Midterm', label: 'Midterm (UTS)' },
  { value: 'Quiz', label: 'Quiz' },
  { value: 'Lab Exam', label: 'Lab / Practical' },
  { value: 'Presentation', label: 'Presentation / Demo' },
  { value: 'Exam', label: 'Other Exam' },
]
const examDates = ref<ExamDateItem[]>([])
const newExam = reactive({
  course: '',
  examType: 'Final Exam',
  label: '',
  date: '',
  time: '',
  note: '',
})

const courseOptions = computed(() =>
  coursesStore.allCourses.map((c) => ({ value: c.code, label: c.code })),
)

watch(
  () => coursesStore.allCourses,
  (list) => {
    if (!newExam.course && list.length > 0) {
      newExam.course = list[0]!.code
    }
  },
  { immediate: true },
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
    const [, prefs, builtins] = await Promise.all([
      coursesStore.load(),
      studyHubApi.listPreferences(),
      studyHubApi.listBuiltinCourses().catch(() => [] as BuiltinCourseCatalogItem[]),
    ])
    builtinCatalog.value = builtins
    const raw = prefs.exam_dates
    if (Array.isArray(raw)) {
      examDates.value = raw
        .filter((x): x is Record<string, unknown> => !!x && typeof x === 'object' && typeof (x as Record<string, unknown>).date === 'string')
        .map((x) => ({
          id: String(x.id ?? ''),
          course: String(x.course ?? '').toUpperCase(),
          examType: String(x.examType ?? 'Exam'),
          label: String(x.label ?? ''),
          date: String(x.date ?? ''),
          time: x.time ? String(x.time) : undefined,
          note: x.note ? String(x.note) : undefined,
        }))
        .sort((a, b) => a.date.localeCompare(b.date) || (a.time ?? '').localeCompare(b.time ?? ''))
    } else {
      examDates.value = []
    }
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to load settings.').message)
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  await loadPrefs()
  if (route.query.addCourse === '1') {
    openCreateCourse('builtin')
    void router.replace({ name: 'settings' })
  }
})

watch(
  () => route.query.addCourse,
  (val) => {
    if (val === '1' && !loading.value) {
      openCreateCourse('builtin')
      void router.replace({ name: 'settings' })
    }
  },
)

function addExamDate() {
  if (!newExam.date || !newExam.course) return
  const examType = newExam.examType || 'Final Exam'
  const label = newExam.label.trim() || `${examType} ${newExam.course}`
  examDates.value = [
    ...examDates.value,
    {
      id: `exam-${Date.now().toString(36)}`,
      course: newExam.course,
      examType,
      label,
      date: newExam.date,
      time: newExam.time.trim() || undefined,
      note: newExam.note.trim() || undefined,
    },
  ].sort((a, b) => a.date.localeCompare(b.date) || (a.time ?? '').localeCompare(b.time ?? ''))
  newExam.label = ''
  newExam.date = ''
  newExam.time = ''
  newExam.note = ''
}

function removeExamDate(id: string) {
  examDates.value = examDates.value.filter((d) => d.id !== id)
}

async function saveExamDates() {
  savingDates.value = true
  try {
    await studyHubApi.putPreference('exam_dates', examDates.value)
    toast.success('Exam schedule saved.')
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to save exam dates.').message)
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
    toast.success('Backup JSON downloaded.')
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to export backup.').message)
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
        throw new Error('File does not contain a valid backup JSON object.')
      }
      if (!Array.isArray(parsed.packages)) {
        throw new Error('Missing required "packages" array in backup file.')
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
      restoreError.value = e instanceof Error ? e.message : 'Unable to read backup file.'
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
      `Backup restored: ${res.packages} packages, ${res.attempts} attempts, ${res.assets} assets.`,
    )
    await loadPrefs()
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to restore backup.').message)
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
    toast.success('Account data cleared. You can re-add built-in courses anytime.')
    await loadPrefs()
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to reset account data.').message)
  } finally {
    resetting.value = false
  }
}
</script>

<template>
  <PageHeader title="Settings" subtitle="Manage your courses, exam countdowns, and account backups." />

  <LoadingState v-if="loading" label="Loading settings…" />

  <div v-else class="stack">
    <!-- Course Management -->
    <section class="panel card" aria-labelledby="courses-heading">
      <div class="card__head">
        <div>
          <h2 id="courses-heading" class="t-h4">
            <BookOpen :size="18" :stroke-width="1.75" aria-hidden="true" />
            Courses
          </h2>
          <p class="t-body-sm t-secondary">
            Add built-in or custom courses, hide them from your sidebar, or remove them from your account without affecting the built-in catalog.
          </p>
        </div>
        <div class="course-head-actions">
          <AppButton size="sm" variant="secondary" :icon="PackagePlus" @click="openCreateCourse('builtin')">
            Add Built-in
          </AppButton>
          <AppButton size="sm" :icon="Plus" @click="openCreateCourse('custom')">
            New Course
          </AppButton>
        </div>
      </div>

      <div v-if="coursesStore.allCourses.length === 0" class="course-empty">
        <p class="t-body-sm t-secondary">
          No courses enrolled yet. Add ready-to-study built-in courses (KASDAD, JARKOMDAT, ENGLISH TOEFL) or create your own custom course.
        </p>
        <div class="course-head-actions">
          <AppButton size="sm" :icon="Sparkles" @click="openCreateCourse('builtin')">
            Browse Built-in Courses
          </AppButton>
          <AppButton size="sm" variant="secondary" :icon="Plus" @click="openCreateCourse('custom')">
            Create Custom Course
          </AppButton>
        </div>
      </div>

      <ul v-else class="course-list">
        <li
          v-for="c in coursesStore.allCourses"
          :key="c.id"
          class="course-row"
          :class="{ 'course-row--inactive': !c.active }"
        >
          <div class="course-row__main">
            <div class="course-row__top">
              <strong>{{ c.code }}</strong>
              <AppBadge :tone="c.active ? 'success' : 'neutral'" :label="c.active ? 'Active' : 'Hidden'" />
              <AppBadge v-if="isOwner && c.inBuiltin" tone="info" label="Built-in" />
            </div>
            <p class="t-body-sm t-secondary">{{ c.name }}</p>
            <div class="course-row__secs">
              <AppBadge v-for="s in c.sections" :key="s.id" tone="outline" :label="s.label" />
            </div>
          </div>

          <div class="course-row__actions">
            <AppButton
              v-if="isOwner && c.inBuiltin"
              size="sm"
              variant="secondary"
              :icon="X"
              :loading="removingBuiltinCode === c.code"
              @click="removeCourseFromBuiltin(c)"
            >
              Unpublish Built-in
            </AppButton>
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
              {{ c.active ? 'Deactivate' : 'Activate' }}
            </AppButton>
            <AppButton
              size="sm"
              variant="destructive"
              :icon="Trash2"
              @click="askDeleteCourse(c)"
            >
              Delete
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
            Export your entire account (courses, packages, history, plans, and assets) to JSON or restore from a previous backup.
          </p>
        </div>
      </div>

      <AppAlert v-if="restoreError" tone="error" title="Invalid backup file">
        {{ restoreError }}
      </AppAlert>

      <div class="backup-actions">
        <AppButton
          :icon="Download"
          :loading="exporting"
          loading-text="Exporting…"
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
          Upcoming Exams
        </h2>
        <AppButton
          size="sm"
          :icon="Save"
          :loading="savingDates"
          loading-text="Saving…"
          @click="saveExamDates"
        >
          Save
        </AppButton>
      </div>

      <div class="exam-form">
        <SelectField v-model="newExam.course" label="Course" :options="courseOptions" />
        <SelectField v-model="newExam.examType" label="Exam type" :options="examTypeOptions" />
        <TextField v-model="newExam.date" label="Date" type="date" />
        <TextField v-model="newExam.time" label="Time (optional)" type="time" />
        <TextField v-model="newExam.label" label="Exam title (optional)" placeholder="e.g., JARKOMDAT Final Exam" />
        <TextField v-model="newExam.note" label="Room / notes" placeholder="e.g., Room 2301 · Open Book" />
        <AppButton variant="secondary" :icon="Plus" :disabled="!newExam.date" @click="addExamDate">
          Add
        </AppButton>
      </div>

      <p v-if="examDates.length === 0" class="t-body-sm t-secondary">
        No upcoming exams scheduled yet.
      </p>
      <ul v-else class="date-list">
        <li v-for="item in examDates" :key="item.id" class="date-item">
          <div class="date-item__info">
            <AppBadge
              tone="outline"
              :label="`${item.course} · ${item.examType || 'Exam'}`"
            />
            <strong>{{ item.label }}</strong>
            <span class="t-body-sm t-secondary">
              · {{ tanggal(`${item.date}T00:00:00`) }}<template v-if="item.time"> · {{ item.time }}</template><template v-if="item.note"> · {{ item.note }}</template>
            </span>
          </div>
          <button
            type="button"
            class="del-btn"
            :aria-label="`Remove ${item.label}`"
            @click="removeExamDate(item.id)"
          >
            <Trash2 :size="16" :stroke-width="1.75" />
          </button>
        </li>
      </ul>
    </section>

    <!-- Reset Account Data -->
    <section class="panel card danger-card" aria-labelledby="reset-heading">
      <h2 id="reset-heading" class="t-h4">
        <RotateCcw :size="18" :stroke-width="1.75" aria-hidden="true" />
        Reset Account Data
      </h2>
      <p class="t-body-sm t-secondary">
        Clear all courses, packages, study plans, and attempt history on this account. Built-in courses remain safe and can be re-added anytime.
      </p>
      <div>
        <AppButton variant="destructive" :icon="RotateCcw" @click="resetModalOpen = true">
          Reset Account Data
        </AppButton>
      </div>
    </section>
  </div>

  <!-- Add / Edit Course Modal -->
  <AppModal
    v-model:open="courseModalOpen"
    size="lg"
    :title="editingCourseId ? 'Edit Course' : 'Add Course'"
    :busy="savingCourse || installingBuiltin !== null"
  >
    <div class="course-modal">
      <div v-if="!editingCourseId" class="modal-tabs" role="tablist" aria-label="Course creation mode">
        <button
          type="button"
          role="tab"
          :aria-selected="courseModalTab === 'builtin'"
          class="modal-tab"
          :class="{ 'modal-tab--active': courseModalTab === 'builtin' }"
          @click="courseModalTab = 'builtin'"
        >
          <PackagePlus :size="15" :stroke-width="1.75" aria-hidden="true" />
          <span>Built-in Courses &amp; Packages</span>
        </button>
        <button
          type="button"
          role="tab"
          :aria-selected="courseModalTab === 'custom'"
          class="modal-tab"
          :class="{ 'modal-tab--active': courseModalTab === 'custom' }"
          @click="courseModalTab = 'custom'"
        >
          <Plus :size="15" :stroke-width="1.75" aria-hidden="true" />
          <span>Create Custom Course</span>
        </button>
      </div>

      <!-- Built-in Packages Catalog Tab -->
      <template v-if="!editingCourseId && courseModalTab === 'builtin'">
        <div class="builtin-banner">
          <p class="t-body-sm t-secondary">
            Pick built-in courses and their complete question banks to add to your sidebar. Syncing never overwrites your existing attempt history.
          </p>
          <AppButton
            size="sm"
            :icon="Sparkles"
            :loading="installingBuiltin === '__ALL__'"
            loading-text="Adding all…"
            :disabled="installingBuiltin !== null"
            @click="installBuiltins()"
          >
            Add All Built-in
          </AppButton>
        </div>

        <ul class="builtin-list">
          <li v-for="item in builtinCatalog" :key="item.code" class="builtin-card">
            <div class="builtin-card__main">
              <div class="builtin-card__top">
                <strong>{{ item.code }}</strong>
                <AppBadge
                  v-if="item.installed && item.active"
                  tone="success"
                  label="Installed"
                />
                <AppBadge
                  v-else-if="item.installed && !item.active"
                  tone="neutral"
                  label="Hidden"
                />
                <span class="t-caption t-secondary">
                  {{ item.packageCount }} packages · {{ item.questionCount }} questions
                </span>
              </div>
              <p class="t-body-sm t-secondary">{{ item.name }}</p>
              <div class="course-row__secs">
                <AppBadge v-for="s in item.sections" :key="s.id" tone="outline" :label="s.label" />
              </div>
            </div>
            <AppButton
              size="sm"
              :variant="item.installed && item.active ? 'secondary' : 'primary'"
              :icon="item.installed && item.active ? Check : Plus"
              :loading="installingBuiltin === item.code"
              loading-text="Syncing…"
              :disabled="installingBuiltin !== null"
              @click="installBuiltins([item.code])"
            >
              {{ item.installed && item.active ? 'Sync Packages' : item.installed ? 'Activate' : 'Add' }}
            </AppButton>
          </li>
        </ul>
      </template>

      <!-- Custom Course Form Tab (or Edit existing course) -->
      <template v-else>
        <AppAlert v-if="courseFormError" tone="error" title="Check your input">
          {{ courseFormError }}
        </AppAlert>

        <TextField
          v-model="courseForm.code"
          label="Course code"
          placeholder="e.g., DATABASES"
          helper="2–24 letters or numbers (auto-uppercased)"
          required
        />
        <TextField
          v-model="courseForm.name"
          label="Full course name"
          placeholder="e.g., Advanced Database Systems"
          required
        />

        <div class="sec-editor">
          <label class="sec-editor__label">Sidebar Sections</label>
          <ul class="sec-chips">
            <li v-for="s in courseForm.sections" :key="s.id" class="sec-chip">
              <span>{{ s.label }}</span>
              <button
                type="button"
                class="sec-chip__x"
                :aria-label="`Remove section ${s.label}`"
                @click="removeSectionDraft(s.id)"
              >
                <X :size="13" :stroke-width="2" />
              </button>
            </li>
          </ul>
          <div class="sec-add">
            <TextField
              v-model="newSectionLabel"
              label="Add a section"
              placeholder="e.g., Worksheets or Mock Exams"
              @keydown.enter.prevent="addSectionDraft"
            />
            <AppButton size="sm" variant="secondary" :icon="Plus" @click="addSectionDraft">
              Add
            </AppButton>
          </div>
        </div>

        <label v-if="isOwner" class="owner-builtin-toggle">
          <input v-model="syncCourseToBuiltin" type="checkbox" class="selection-checkbox" />
          <span>
            <strong>{{ editingCourseId ? 'Also sync changes to the Built-in Catalog' : 'Also publish to the Built-in Catalog' }}</strong>
            <span class="t-caption t-secondary">Makes this course available for all users to install from Settings.</span>
          </span>
        </label>
      </template>
    </div>

    <template #footer>
      <AppButton
        variant="secondary"
        :disabled="savingCourse || installingBuiltin !== null"
        @click="courseModalOpen = false"
      >
        {{ !editingCourseId && courseModalTab === 'builtin' ? 'Close' : 'Cancel' }}
      </AppButton>
      <AppButton
        v-if="editingCourseId || courseModalTab === 'custom'"
        :loading="savingCourse"
        loading-text="Saving…"
        @click="saveCourse"
      >
        Save
      </AppButton>
    </template>
  </AppModal>

  <!-- Delete Enrolled Course Modal -->
  <AppModal
    v-model:open="deleteCourseModalOpen"
    :title="deleteCourseTarget ? `Delete ${deleteCourseTarget.code}?` : 'Delete course?'"
    :description="
      deleteCourseTarget
        ? `This removes ${deleteCourseTarget.code} along with its practice packages and attempt history from your account. The built-in catalog is not affected — you can re-add built-in courses anytime.`
        : ''
    "
    :busy="deletingCourse"
  >
    <template #footer>
      <AppButton variant="secondary" :disabled="deletingCourse" @click="deleteCourseModalOpen = false">
        Cancel
      </AppButton>
      <AppButton
        variant="destructive"
        :loading="deletingCourse"
        loading-text="Deleting…"
        @click="confirmDeleteCourse"
      >
        Delete Course
      </AppButton>
    </template>
  </AppModal>

  <!-- Restore Confirmation Modal -->
  <AppModal
    v-model:open="restoreModalOpen"
    title="Restore backup?"
    description="Your current account data will be replaced with the contents of this backup file."
    :busy="restoring"
  >
    <dl v-if="pendingBackupSummary" class="restore-meta">
      <div><dt>File</dt><dd>{{ pendingBackupSummary.filename }}</dd></div>
      <div><dt>Packages</dt><dd>{{ pendingBackupSummary.packages }}</dd></div>
      <div><dt>Attempts</dt><dd>{{ pendingBackupSummary.attempts }}</dd></div>
      <div><dt>Assets</dt><dd>{{ pendingBackupSummary.assets }}</dd></div>
    </dl>
    <template #footer>
      <AppButton variant="secondary" :disabled="restoring" @click="restoreModalOpen = false">
        Cancel
      </AppButton>
      <AppButton :loading="restoring" loading-text="Restoring…" @click="confirmRestore">
        Restore
      </AppButton>
    </template>
  </AppModal>

  <!-- Reset Seed Confirmation Modal -->
  <AppModal
    v-model:open="resetModalOpen"
    title="Reset all account data?"
    description="All enrolled courses, practice packages, study plans, and attempt history on this account will be cleared. You can re-add built-in packages anytime."
    :busy="resetting"
  >
    <template #footer>
      <AppButton variant="secondary" :disabled="resetting" @click="resetModalOpen = false">
        Cancel
      </AppButton>
      <AppButton
        variant="destructive"
        :loading="resetting"
        loading-text="Resetting…"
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
.course-head-actions {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.course-empty {
  display: flex;
  flex-direction: column;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-4);
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.modal-tabs {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: 4px;
  padding: 4px;
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.modal-tab {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 38px;
  padding: 0 var(--space-3);
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
  cursor: pointer;
}
.modal-tab--active {
  background: var(--bg-surface);
  color: var(--text-primary);
  box-shadow: var(--shadow-1);
}
.builtin-banner {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  border: 1px solid var(--border-default);
}
.builtin-banner p {
  flex: 1 1 280px;
}
.builtin-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  margin: 0;
  padding: 0;
  list-style: none;
  max-height: 46vh;
  overflow-y: auto;
  padding-right: 2px;
}
.builtin-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
}
.builtin-card__main {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
  flex: 1 1 300px;
}
.builtin-card__top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
  font-size: 15px;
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
.owner-builtin-toggle {
  display: flex;
  align-items: flex-start;
  gap: var(--space-3);
  padding: var(--space-3) var(--space-4);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  border: 1px solid var(--border-default);
  font-size: 13px;
  cursor: pointer;
}
.owner-builtin-toggle > span {
  display: flex;
  flex-direction: column;
  gap: 2px;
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
  grid-template-columns: repeat(3, minmax(0, 1fr));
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
