<script setup lang="ts">
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  CheckCircle2,
  Copy,
  FileJson,
  FileUp,
  ImagePlus,
  Pencil,
  Save,
  Sparkles,
  Trash2,
  Upload,
} from 'lucide-vue-next'
import { studyHubApi, type MediaAssetItem } from '@/api/studyHub'
import type { Package, PackageSummary } from '@/schemas/package.schema'
import { QUESTION_TYPE_LABEL } from '@/schemas/question.schema'
import { validatePracticeImport, type ValidationResult } from '@/domain/importValidator'
import { buildPracticeAiPrompt } from '@/domain/promptGenerator'
import { useCoursesStore } from '@/stores/courses'
import { useToast } from '@/composables/useToast'
import { parseApiError } from '@/utils/apiError'
import { angka, tanggalJam } from '@/utils/format'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppModal from '@/components/ui/AppModal.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import SelectField from '@/components/ui/SelectField.vue'
import TabBar from '@/components/ui/TabBar.vue'
import TextField from '@/components/ui/TextField.vue'
import RichContent from '@/components/content/RichContent.vue'
import MediaViewer from '@/components/content/MediaViewer.vue'

const route = useRoute()
const router = useRouter()
const toast = useToast()
const coursesStore = useCoursesStore()

const activeTab = ref('import')
const TABS = [
  { id: 'import', label: 'Import JSON' },
  { id: 'prompt', label: 'Prompt AI' },
  { id: 'assets', label: 'Aset Gambar' },
  { id: 'manage', label: 'Kelola' },
]

// Target course & section selectors
const selectedCourseCode = ref<string>('')
const selectedSection = ref<string>('latihan-scele')
const overrideTarget = ref(true)

const selectedCourse = computed(
  () => coursesStore.findCourse(selectedCourseCode.value) ?? coursesStore.allCourses[0],
)
const availableSections = computed(() =>
  (selectedCourse.value?.sections ?? []).map((s) => ({ value: s.id, label: s.label })),
)

watch(
  () => coursesStore.allCourses,
  (list) => {
    if (!selectedCourseCode.value && list.length > 0) {
      selectedCourseCode.value = list[0]!.code
      selectedSection.value = list[0]!.sections[0]?.id ?? 'latihan-scele'
    }
  },
  { immediate: true },
)

watch(selectedCourseCode, () => {
  const validIds = (selectedCourse.value?.sections ?? []).map((s) => s.id)
  if (validIds.length && !validIds.includes(selectedSection.value)) {
    selectedSection.value = validIds[0] ?? 'latihan-scele'
  }
})

// JSON editor & validation state
const jsonText = ref('')
const editingPackageId = ref<string | null>(null)
const savingImport = ref(false)
const fileInputRef = ref<HTMLInputElement | null>(null)
const jsonDragOver = ref(false)

const practiceValidation = ref<ValidationResult<Package> | null>(null)

// Catalog & Assets state
const packages = ref<PackageSummary[]>([])
const assets = ref<MediaAssetItem[]>([])
const loadingManage = ref(false)
const assetDragOver = ref(false)
const uploadingAsset = ref(false)
const assetInputRef = ref<HTMLInputElement | null>(null)
const customAssetName = ref('')

// Delete confirmation modal
const deleteTarget = ref<{ kind: 'package' | 'asset'; id: string; label: string } | null>(null)
const deleteModalOpen = ref(false)
const deleting = ref(false)

// AI Prompt Generator form
const promptForm = reactive({
  topics: 'Normalisasi Basis Data, Use Case & Activity Diagram',
  difficulty: 'medium' as 'easy' | 'medium' | 'hard',
  figCount: 2,
  mcCount: 2,
  tfCount: 2,
  suggestedMinutes: 45,
  includeLatex: true,
  includeMermaid: true,
  allowOpenBook: false,
})

const COURSE_OPTIONS = computed(() =>
  coursesStore.allCourses.map((c) => ({ value: c.code, label: `${c.code} — ${c.name}` })),
)
const DIFF_OPTIONS = [
  { value: 'easy', label: 'Mudah' },
  { value: 'medium', label: 'Sedang' },
  { value: 'hard', label: 'Sulit' },
]

const assetNameSet = computed(() => new Set(assets.value.map((a) => a.name)))

const generatedPrompt = computed(() =>
  buildPracticeAiPrompt({
    courseCode: selectedCourse.value?.code ?? 'UMUM',
    courseName: selectedCourse.value?.name ?? 'Mata Kuliah',
    section: selectedSection.value,
    topics: promptForm.topics,
    difficulty: promptForm.difficulty,
    figCount: Math.max(0, Number(promptForm.figCount) || 0),
    mcCount: Math.max(0, Number(promptForm.mcCount) || 0),
    tfCount: Math.max(0, Number(promptForm.tfCount) || 0),
    suggestedMinutes: Math.max(5, Number(promptForm.suggestedMinutes) || 45),
    includeLatex: promptForm.includeLatex,
    includeMermaid: promptForm.includeMermaid,
    allowOpenBook: promptForm.allowOpenBook,
  }),
)

function applyRouteQueryDefaults() {
  const qCourse = route.query.course ? String(route.query.course) : ''
  const qSection = route.query.section ? String(route.query.section).toLowerCase() : ''
  if (qCourse) {
    const found = coursesStore.findCourse(qCourse)
    if (found) selectedCourseCode.value = found.code
  }
  if (qSection && selectedCourse.value) {
    const valid = selectedCourse.value.sections.some((s) => s.id === qSection)
    if (valid) selectedSection.value = qSection
  }
}

async function refreshLists() {
  loadingManage.value = true
  try {
    const [p, a] = await Promise.all([
      studyHubApi.listPackages(),
      studyHubApi.listAssets(),
    ])
    packages.value = p
    assets.value = a
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal memuat daftar paket & aset.').message)
  } finally {
    loadingManage.value = false
  }
}

onMounted(() => {
  applyRouteQueryDefaults()
  void refreshLists()
})

function runValidation() {
  practiceValidation.value = validatePracticeImport(
    jsonText.value,
    {
      course: selectedCourse.value?.code ?? 'UMUM',
      section: selectedSection.value,
      overrideTarget: overrideTarget.value,
    },
    assetNameSet.value,
  )
}

watch([selectedCourseCode, selectedSection, overrideTarget], () => {
  if (jsonText.value.trim()) runValidation()
})

const activeErrors = computed(() => practiceValidation.value?.errors ?? [])
const activeWarnings = computed(() => practiceValidation.value?.warnings ?? [])
const canSave = computed(() =>
  Boolean(practiceValidation.value?.valid && practiceValidation.value.items.length > 0),
)

async function saveImport() {
  runValidation()
  if (!canSave.value || !practiceValidation.value) return
  savingImport.value = true
  try {
    if (editingPackageId.value && practiceValidation.value.items.length === 1) {
      await studyHubApi.updatePackage(editingPackageId.value, practiceValidation.value.items[0]!)
      toast.success('Paket latihan berhasil diperbarui.')
    } else {
      await studyHubApi.importPackages(practiceValidation.value.items)
      toast.success(`${practiceValidation.value.items.length} paket latihan berhasil disimpan.`)
    }
    editingPackageId.value = null
    await refreshLists()
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal menyimpan hasil import.').message)
  } finally {
    savingImport.value = false
  }
}

function handleJsonFile(file: File | undefined) {
  if (!file) return
  const reader = new FileReader()
  reader.onload = () => {
    jsonText.value = String(reader.result ?? '')
    editingPackageId.value = null
    runValidation()
  }
  reader.readAsText(file, 'utf-8')
}

function onJsonFileChange(e: Event) {
  const input = e.target as HTMLInputElement
  handleJsonFile(input.files?.[0])
  input.value = ''
}

function onJsonDrop(e: DragEvent) {
  jsonDragOver.value = false
  handleJsonFile(e.dataTransfer?.files?.[0])
}

function loadValidSample() {
  editingPackageId.value = null
  const cCode = selectedCourse.value?.code ?? 'UMUM'
  const cSlug = selectedCourse.value?.slug ?? 'umum'
  const sample = {
    id: `${cSlug}-${selectedSection.value}-contoh-import`,
    course: cCode,
    section: selectedSection.value,
    title: `${coursesStore.sectionLabel(cCode, selectedSection.value)} ${cCode} — Paket Latihan Hasil Import`,
    description: 'Contoh paket latihan valid berisi ketiga tipe soal (Fill-in-Group, Pilihan Ganda, Benar/Salah).',
    suggestedMinutes: 30,
    topics: ['Normalisasi', 'Desain Sistem'],
    difficulty: 'medium',
    allowOpenBook: false,
    questions: [
      {
        id: 'q1',
        type: 'fill_in_group',
        points: 20,
        topic: 'Normalisasi',
        difficulty: 'medium',
        stem: 'Sebuah layanan memproses $N = 120$ permintaan dalam $t = 4$ detik dengan ukuran payload rata-rata $2.5$ KB.',
        template: '- Throughput rata-rata $\\lambda$ = {{tp}}\n- Bentuk normal yang menghilangkan dependensi transitif adalah {{nf}}.',
        blanks: [
          { id: 'tp', inputType: 'number', answer: 30, decimals: 1, unit: 'req/s', weight: 1 },
          {
            id: 'nf',
            inputType: 'radio',
            answer: '3nf',
            options: [
              { id: '1nf', label: '1NF' },
              { id: '2nf', label: '2NF' },
              { id: '3nf', label: '3NF' },
            ],
            weight: 1,
          },
        ],
        explanation: 'Throughput $= 120 / 4 = 30$ req/s dan 3NF menghilangkan ketergantungan transitif atribut non-kunci.',
        workedSteps: ['Hitung $\\lambda = N / t = 120 / 4 = 30$ req/s.', 'Identifikasi definisi 3NF.'],
      },
      {
        id: 'q2',
        type: 'multiple_choice',
        points: 15,
        topic: 'Desain Sistem',
        difficulty: 'easy',
        stem: 'Diagram UML manakah yang paling tepat untuk memodelkan urutan pesan antar objek berdasarkan waktu?',
        options: [
          { id: 'a', text: 'Sequence Diagram' },
          { id: 'b', text: 'Use Case Diagram' },
          { id: 'c', text: 'Deployment Diagram' },
        ],
        correctOptionIds: ['a'],
        explanation: 'Sequence Diagram menonjolkan urutan kronologis pesan antar lifeline.',
      },
      {
        id: 'q3',
        type: 'true_false',
        points: 15,
        topic: 'Normalisasi',
        difficulty: 'easy',
        stem: 'Sebuah tabel yang sudah memenuhi **1NF** otomatis sudah bebas dari *partial dependency* dan *transitive dependency*.',
        correctAnswer: false,
        referenceReason: 'Salah. 1NF hanya menjamin nilai atribut atomik; partial dependency dihilangkan di 2NF dan transitive dependency di 3NF.',
        explanation: 'Normalisasi berlangsung bertahap dari 1NF → 2NF → 3NF → BCNF.',
      },
    ],
  }
  jsonText.value = JSON.stringify(sample, null, 2)
  runValidation()
}

function loadInvalidSample() {
  editingPackageId.value = null
  const invalid = {
    id: 'contoh-error-validasi',
    course: selectedCourse.value?.code ?? 'UMUM',
    section: selectedSection.value,
    title: 'Paket Uji Validasi Error',
    description: 'Sengaja memuat 3 kesalahan skema untuk menguji pesan error spesifik.',
    suggestedMinutes: 30,
    topics: ['Uji Validasi'],
    difficulty: 'medium',
    questions: [
      {
        id: 'q3',
        type: 'fill_in_group',
        points: 15,
        stem: 'Uji token di dalam delimiter LaTeX dan opsi radio kurang dari 2.',
        template: 'Bobot baru $w = {{w11}}$ dengan aktivasi {{act2}} dan variabel tak dikenal {{x1}}.',
        blanks: [
          { id: 'w11', inputType: 'number', answer: 0.5 },
          {
            id: 'act2',
            inputType: 'radio',
            answer: 'relu',
            options: [{ id: 'relu', label: 'ReLU' }],
          },
        ],
      },
    ],
  }
  jsonText.value = JSON.stringify(invalid, null, 2)
  runValidation()
}

async function copyPrompt() {
  try {
    await navigator.clipboard.writeText(generatedPrompt.value)
    toast.success('Prompt untuk AI disalin ke clipboard.')
  } catch {
    toast.error('Gagal menyalin prompt ke clipboard.')
  }
}

async function copyAssetRef(refStr: string) {
  try {
    await navigator.clipboard.writeText(refStr)
    toast.success(`Disalin: ${refStr}`)
  } catch {
    toast.error('Gagal menyalin referensi aset.')
  }
}

async function uploadImageFiles(files: FileList | null | undefined) {
  if (!files || files.length === 0) return
  uploadingAsset.value = true
  try {
    for (const file of Array.from(files)) {
      const preferred = files.length === 1 ? customAssetName.value.trim() : ''
      const saved = await studyHubApi.uploadAsset(file, preferred || undefined)
      toast.success(`Aset "${saved.name}" tersimpan (${saved.reference}).`)
    }
    customAssetName.value = ''
    assets.value = await studyHubApi.listAssets()
    if (jsonText.value.trim()) runValidation()
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal mengunggah gambar.').message)
  } finally {
    uploadingAsset.value = false
  }
}

function onAssetFileChange(e: Event) {
  const input = e.target as HTMLInputElement
  void uploadImageFiles(input.files)
  input.value = ''
}

function onAssetDrop(e: DragEvent) {
  assetDragOver.value = false
  void uploadImageFiles(e.dataTransfer?.files)
}

async function editPackage(pkgSummary: PackageSummary) {
  try {
    const full = await studyHubApi.getPackage(pkgSummary.id)
    selectedCourseCode.value = full.course
    selectedSection.value = full.section === 'uas' ? 'uas' : 'kuis'
    overrideTarget.value = false
    editingPackageId.value = full.id
    const editable = {
      id: full.id,
      course: full.course,
      section: full.section,
      title: full.title,
      description: full.description,
      suggestedMinutes: full.suggestedMinutes,
      topics: full.topics,
      difficulty: full.difficulty,
      allowOpenBook: full.allowOpenBook,
      ...(full.cheatSheet ? { cheatSheet: full.cheatSheet } : {}),
      questions: full.questions,
    }
    jsonText.value = JSON.stringify(editable, null, 2)
    activeTab.value = 'import'
    runValidation()
    toast.success(`Memuat "${full.title}" ke editor JSON.`)
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal memuat detail paket.').message)
  }
}

function askDelete(kind: 'package' | 'asset', id: string, label: string) {
  deleteTarget.value = { kind, id, label }
  deleteModalOpen.value = true
}

async function confirmDelete() {
  if (!deleteTarget.value || deleting.value) return
  deleting.value = true
  try {
    if (deleteTarget.value.kind === 'package') {
      await studyHubApi.deletePackage(deleteTarget.value.id)
    } else {
      await studyHubApi.deleteAsset(deleteTarget.value.id)
    }
    toast.success(`"${deleteTarget.value.label}" dihapus.`)
    deleteModalOpen.value = false
    deleteTarget.value = null
    await refreshLists()
  } catch (e) {
    toast.error(parseApiError(e, 'Gagal menghapus item.').message)
  } finally {
    deleting.value = false
  }
}

function openCreatedPackage(pkg: Package) {
  const c = coursesStore.findCourse(pkg.course)
  if (!c) return
  void router.push({
    name: 'section-detail',
    params: { course: c.slug, section: pkg.section, packageId: pkg.id },
  })
}
</script>

<template>
  <PageHeader title="Import" />

  <TabBar v-model="activeTab" :tabs="TABS" label="Bagian Import" />

  <!-- TAB 1: IMPORT JSON -->
  <div v-if="activeTab === 'import'" class="stack">
    <section class="panel card">
      <div class="target-grid">
        <SelectField v-model="selectedCourseCode" label="Mata kuliah" :options="COURSE_OPTIONS" />
        <SelectField v-model="selectedSection" label="Section" :options="availableSections" />
      </div>

      <label class="inline-check">
        <input v-model="overrideTarget" type="checkbox" class="selection-checkbox" />
        <span>
          Timpa target ke <strong>{{ selectedCourse?.code ?? 'UMUM' }} · {{ coursesStore.sectionLabel(selectedCourse?.code, selectedSection) }}</strong>
        </span>
      </label>

      <div
        class="dropzone"
        :class="{ 'dropzone--over': jsonDragOver }"
        @dragover.prevent="jsonDragOver = true"
        @dragleave="jsonDragOver = false"
        @drop.prevent="onJsonDrop"
      >
        <FileJson :size="24" :stroke-width="1.75" aria-hidden="true" />
        <div>
          <p class="t-label">Tarik file <code>.json</code> ke sini</p>
        </div>
        <input
          ref="fileInputRef"
          type="file"
          accept=".json,application/json"
          class="visually-hidden"
          @change="onJsonFileChange"
        />
        <AppButton size="sm" variant="secondary" :icon="Upload" @click="fileInputRef?.click()">
          Pilih .json
        </AppButton>
      </div>

      <div class="editor-head">
        <label for="import-json-area" class="t-label">
          {{ editingPackageId ? `Edit (${editingPackageId})` : 'JSON' }}
        </label>
        <div class="editor-tools">
          <button type="button" class="link-btn" @click="loadValidSample">Contoh valid</button>
          <button type="button" class="link-btn" @click="loadInvalidSample">Contoh error</button>
          <button
            v-if="jsonText"
            type="button"
            class="link-btn"
            @click="
              () => {
                jsonText = ''
                editingPackageId = null
                practiceValidation = null
              }
            "
          >
            Bersihkan
          </button>
        </div>
      </div>

      <textarea
        id="import-json-area"
        v-model="jsonText"
        rows="12"
        class="json-area"
        placeholder="Tempel JSON paket soal di sini…"
      />

      <div class="editor-actions">
        <AppButton variant="secondary" :icon="CheckCircle2" :disabled="!jsonText.trim()" @click="runValidation">
          Validasi &amp; Preview
        </AppButton>
        <AppButton
          :icon="Save"
          :disabled="!canSave"
          :loading="savingImport"
          loading-text="Menyimpan…"
          @click="saveImport"
        >
          {{ editingPackageId ? 'Simpan Perubahan' : 'Simpan' }}
        </AppButton>
      </div>
    </section>

    <!-- Validation Errors -->
    <AppAlert v-if="activeErrors.length > 0" tone="error" :title="`${activeErrors.length} kesalahan validasi`">
      <ul class="err-list">
        <li v-for="(err, idx) in activeErrors" :key="idx">{{ err }}</li>
      </ul>
    </AppAlert>

    <!-- Validation Warnings -->
    <AppAlert v-if="activeWarnings.length > 0" tone="warning" title="Peringatan aset">
      <ul class="err-list">
        <li v-for="(w, idx) in activeWarnings" :key="idx">{{ w }}</li>
      </ul>
    </AppAlert>

    <!-- Preview Practice Packages -->
    <template v-if="practiceValidation?.valid">
      <AppAlert tone="success" :title="`${practiceValidation.items.length} paket valid — siap disimpan`" />

      <article v-for="pkg in practiceValidation.items" :key="pkg.id" class="panel card">
        <header class="prev-head">
          <div>
            <div class="prev-tags">
              <AppBadge tone="info" :label="`${pkg.course} · ${pkg.section.toUpperCase()}`" />
              <AppBadge tone="outline" :label="`${pkg.questions.length} soal`" />
              <AppBadge tone="outline" :label="`${pkg.suggestedMinutes} menit`" />
            </div>
            <h2 class="t-h4">{{ pkg.title }}</h2>
            <p class="t-body-sm t-secondary">{{ pkg.description }}</p>
          </div>
          <AppButton size="sm" variant="tertiary" @click="openCreatedPackage(pkg)">
            Buka setelah simpan
          </AppButton>
        </header>

        <div class="prev-list">
          <div v-for="(q, qi) in pkg.questions" :key="q.id" class="prev-q">
            <div class="prev-q__head">
              <strong>Soal {{ qi + 1 }} ({{ q.id }})</strong>
              <AppBadge tone="info" :label="QUESTION_TYPE_LABEL[q.type]" />
              <span class="t-caption t-secondary">{{ angka(q.points) }} poin</span>
            </div>
            <RichContent :content="q.stem" />
            <MediaViewer v-for="(m, mi) in q.media ?? []" :key="mi" :media="m" />

            <ul v-if="q.type === 'multiple_choice'" class="prev-opts">
              <li
                v-for="opt in q.options"
                :key="opt.id"
                :class="{ 'prev-opt--key': q.correctOptionIds.includes(opt.id) }"
              >
                <strong>{{ opt.id.toUpperCase() }}.</strong>
                <RichContent :content="opt.text" inline />
              </li>
            </ul>

            <div v-else-if="q.type === 'true_false'" class="prev-tf">
              <p>Kunci: <strong>{{ q.correctAnswer ? 'Benar' : 'Salah' }}</strong></p>
              <p class="t-body-sm t-secondary">Alasan referensi: {{ q.referenceReason }}</p>
            </div>

            <div v-else-if="q.type === 'essay'" class="prev-tf">
              <p><strong>Esai</strong></p>
              <RichContent :content="q.referenceAnswer" />
            </div>

            <div v-else class="prev-fig">
              <p class="t-caption t-secondary">{{ q.blanks.length }} kotak isian:</p>
              <div class="prev-blanks">
                <span v-for="b in q.blanks" :key="b.id" class="blank-chip">
                  <code>{{ b.id }}</code> ({{ b.inputType }}) = <strong>{{ Array.isArray(b.answer) ? b.answer.join('/') : b.answer }}</strong>
                  <template v-if="b.unit"> {{ b.unit }}</template>
                </span>
              </div>
            </div>
          </div>
        </div>
      </article>
    </template>
  </div>

  <!-- TAB 2: AI PROMPT GENERATOR -->
  <div v-else-if="activeTab === 'prompt'" class="stack">
    <section class="panel card">
      <div class="card-head-row">
        <h2 class="t-h4">
          <Sparkles :size="18" :stroke-width="1.75" aria-hidden="true" />
          Prompt AI
        </h2>
        <AppButton :icon="Copy" @click="copyPrompt">Salin Prompt</AppButton>
      </div>

      <div class="target-grid">
        <SelectField v-model="selectedCourseCode" label="Mata kuliah" :options="COURSE_OPTIONS" />
        <SelectField v-model="selectedSection" label="Section" :options="availableSections" />
      </div>

      <div class="target-grid">
        <TextField
          v-model="promptForm.topics"
          label="Topik materi"
          placeholder="cth. Backpropagation, Softmax, Regularisasi"
        />
        <SelectField v-model="promptForm.difficulty" label="Kesulitan" :options="DIFF_OPTIONS" />
      </div>

      <div class="num-grid">
        <label class="num-field">
          <span class="t-label">Isian Singkat</span>
          <input v-model.number="promptForm.figCount" type="number" min="0" max="20" class="num-input" />
        </label>
        <label class="num-field">
          <span class="t-label">Pilihan Ganda</span>
          <input v-model.number="promptForm.mcCount" type="number" min="0" max="30" class="num-input" />
        </label>
        <label class="num-field">
          <span class="t-label">Benar/Salah</span>
          <input v-model.number="promptForm.tfCount" type="number" min="0" max="20" class="num-input" />
        </label>
        <label class="num-field">
          <span class="t-label">Durasi (menit)</span>
          <input v-model.number="promptForm.suggestedMinutes" type="number" min="5" max="300" class="num-input" />
        </label>
      </div>

      <div class="check-row">
        <label class="inline-check">
          <input v-model="promptForm.includeLatex" type="checkbox" class="selection-checkbox" />
          <span>LaTeX</span>
        </label>
        <label class="inline-check">
          <input v-model="promptForm.includeMermaid" type="checkbox" class="selection-checkbox" />
          <span>Mermaid</span>
        </label>
        <label class="inline-check">
          <input v-model="promptForm.allowOpenBook" type="checkbox" class="selection-checkbox" />
          <span>Open Book</span>
        </label>
      </div>

      <pre class="prompt-preview">{{ generatedPrompt }}</pre>
    </section>
  </div>

  <!-- TAB 3: IMAGE ASSETS -->
  <div v-else-if="activeTab === 'assets'" class="stack">
    <section class="panel card">
      <h2 class="t-h4">Aset Gambar</h2>
      <p class="t-body-sm t-secondary">
        Rujuk di JSON dengan <code>asset:&lt;nama&gt;</code>.
      </p>

      <TextField
        v-model="customAssetName"
        label="Nama aset (opsional)"
        placeholder="cth. topologi-vlan.png"
      />

      <div
        class="dropzone"
        :class="{ 'dropzone--over': assetDragOver }"
        @dragover.prevent="assetDragOver = true"
        @dragleave="assetDragOver = false"
        @drop.prevent="onAssetDrop"
      >
        <ImagePlus :size="26" :stroke-width="1.75" aria-hidden="true" />
        <div>
          <p class="t-label">Tarik gambar ke sini</p>
          <p class="t-caption t-secondary">PNG / JPG / WEBP / SVG · maks 10 MB</p>
        </div>
        <input
          ref="assetInputRef"
          type="file"
          accept="image/*"
          multiple
          class="visually-hidden"
          @change="onAssetFileChange"
        />
        <AppButton
          size="sm"
          :icon="Upload"
          :loading="uploadingAsset"
          loading-text="Mengunggah…"
          @click="assetInputRef?.click()"
        >
          Pilih Gambar
        </AppButton>
      </div>
    </section>

    <section v-if="assets.length === 0" class="panel">
      <EmptyState :icon="ImagePlus" title="Belum ada aset gambar" />
    </section>

    <div v-else class="asset-grid">
      <article v-for="asset in assets" :key="asset.id" class="panel asset-card">
        <div class="asset-card__thumb">
          <img :src="asset.url" :alt="asset.name" loading="lazy" />
        </div>
        <div class="asset-card__info">
          <p class="asset-card__name">{{ asset.name }}</p>
          <p class="t-caption t-secondary">
            {{ Math.max(1, Math.round(asset.sizeBytes / 1024)) }} KB · {{ tanggalJam(asset.createdAt) }}
          </p>
          <code class="asset-ref">{{ asset.reference }}</code>
        </div>
        <div class="asset-card__actions">
          <AppButton size="sm" variant="secondary" :icon="Copy" @click="copyAssetRef(asset.reference)">
            Salin
          </AppButton>
          <AppButton
            size="sm"
            variant="destructive"
            :icon="Trash2"
            @click="askDelete('asset', asset.name, asset.name)"
          >
            Hapus
          </AppButton>
        </div>
      </article>
    </div>
  </div>

  <!-- TAB 4: MANAGE EXISTING PACKAGES -->
  <div v-else class="stack">
    <section class="panel card">
      <div class="card-head-row">
        <h2 class="t-h4">Paket Latihan ({{ packages.length }})</h2>
        <AppButton size="sm" variant="secondary" :icon="FileUp" @click="activeTab = 'import'">
          Import
        </AppButton>
      </div>

      <p v-if="loadingManage" class="t-body-sm t-secondary">Memuat daftar…</p>
      <ul v-else class="manage-list">
        <li v-for="p in packages" :key="p.id" class="manage-item">
          <div class="manage-item__main">
            <div class="prev-tags">
              <AppBadge tone="outline" :label="`${p.course} · ${p.section.toUpperCase()}`" />
              <span class="t-caption t-secondary">{{ p.questionCount }} soal · {{ angka(p.totalPoints) }} poin</span>
            </div>
            <strong>{{ p.title }}</strong>
          </div>
          <div class="manage-item__actions">
            <AppButton size="sm" variant="secondary" :icon="Pencil" @click="editPackage(p)">
              Edit JSON
            </AppButton>
            <AppButton
              size="sm"
              variant="destructive"
              :icon="Trash2"
              @click="askDelete('package', p.id, p.title)"
            >
              Hapus
            </AppButton>
          </div>
        </li>
      </ul>
    </section>
  </div>

  <AppModal
    v-model:open="deleteModalOpen"
    title="Hapus item?"
    :description="deleteTarget ? `Hapus permanen &quot;${deleteTarget.label}&quot;?` : ''"
    :busy="deleting"
  >
    <template #footer>
      <AppButton variant="secondary" :disabled="deleting" @click="deleteModalOpen = false">
        Batal
      </AppButton>
      <AppButton variant="destructive" :loading="deleting" loading-text="Menghapus…" @click="confirmDelete">
        Ya, Hapus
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
.card-head-row {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
}
.card-head-row h2 {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
}
.target-grid {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
}
.num-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-3);
}
.num-field {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.num-input {
  height: 42px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  font-weight: 600;
}
.check-row {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-4);
}
.inline-check {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  font-size: 14px;
  cursor: pointer;
}
.dropzone {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-4) var(--space-5);
  border: 2px dashed var(--border-strong);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  transition:
    border-color 140ms ease,
    background-color 140ms ease;
}
.dropzone--over {
  border-color: var(--action-primary);
  background: var(--action-primary-subtle);
}
.editor-head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.editor-tools {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-3);
}
.link-btn {
  padding: 0;
  border: 0;
  background: none;
  font-size: 13px;
  font-weight: 600;
  color: var(--action-primary);
  text-decoration: underline;
}
.json-area {
  width: 100%;
  min-height: 260px;
  padding: var(--space-3) var(--space-4);
  border: 1px solid var(--border-strong);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  font-family: ui-monospace, 'Cascadia Code', Consolas, monospace;
  font-size: 13px;
  line-height: 20px;
  resize: vertical;
}
.json-area:focus {
  outline: none;
  border: 2px solid var(--action-primary);
}
.editor-actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: var(--space-3);
}
.err-list {
  margin: var(--space-1) 0 0;
  padding-left: var(--space-5);
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 14px;
}
.prev-head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding-bottom: var(--space-3);
  border-bottom: 1px solid var(--divider);
}
.prev-tags {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
  margin-bottom: 4px;
}
.prev-list {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
.prev-q {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  padding: var(--space-4);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.prev-q__head {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.prev-opts {
  margin: 0;
  padding: 0;
  list-style: none;
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 14px;
}
.prev-opts li {
  padding: 4px var(--space-3);
  border-radius: var(--radius-sm);
  background: var(--bg-surface);
  border: 1px solid var(--divider);
}
.prev-opt--key {
  border-color: var(--success) !important;
  background: var(--success-subtle) !important;
}
.prev-tf,
.prev-fig {
  display: flex;
  flex-direction: column;
  gap: 6px;
}
.prev-blanks {
  display: flex;
  flex-wrap: wrap;
  gap: 6px;
}
.blank-chip {
  padding: 2px 8px;
  border-radius: var(--radius-sm);
  border: 1px solid var(--border-default);
  background: var(--bg-surface);
  font-size: 12px;
}
.prev-slides {
  margin: 0;
  padding-left: var(--space-5);
  display: flex;
  flex-direction: column;
  gap: 4px;
  font-size: 14px;
}
.prompt-preview {
  margin: 0;
  padding: var(--space-4);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  font-family: ui-monospace, 'Cascadia Code', Consolas, monospace;
  font-size: 12.5px;
  line-height: 19px;
  white-space: pre-wrap;
  max-height: 460px;
  overflow-y: auto;
}
.asset-grid {
  display: grid;
  grid-template-columns: repeat(auto-fill, minmax(240px, 1fr));
  gap: var(--space-4);
}
.asset-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-4);
}
.asset-card__thumb {
  height: 140px;
  border-radius: var(--radius-md);
  background: var(--bg-page);
  border: 1px solid var(--divider);
  display: flex;
  align-items: center;
  justify-content: center;
  overflow: hidden;
}
.asset-card__thumb img {
  max-height: 100%;
  max-width: 100%;
  object-fit: contain;
}
.asset-card__info {
  display: flex;
  flex-direction: column;
  gap: 4px;
  min-width: 0;
}
.asset-card__name {
  font-size: 14px;
  font-weight: 700;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.asset-ref {
  font-size: 12px;
  padding: 2px 6px;
  border-radius: var(--radius-sm);
  background: var(--bg-page);
  overflow-wrap: anywhere;
}
.asset-card__actions {
  display: flex;
  gap: var(--space-2);
}
.manage-list {
  display: flex;
  flex-direction: column;
  margin: 0;
  padding: 0;
  list-style: none;
}
.manage-item {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-3) 0;
  border-top: 1px solid var(--divider);
}
.manage-item:first-child {
  border-top: 0;
  padding-top: 0;
}
.manage-item__main {
  display: flex;
  flex-direction: column;
  gap: 2px;
  flex: 1 1 280px;
  min-width: 0;
}
.manage-item__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}
@media (max-width: 760px) {
  .target-grid,
  .num-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 640px) {
  .card {
    padding: var(--space-4);
  }
  .target-grid {
    grid-template-columns: minmax(0, 1fr);
  }
  .editor-actions :deep(.btn) {
    width: 100%;
  }
}
</style>
