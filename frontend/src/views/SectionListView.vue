<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { FileUp, PackageOpen, Search, SearchX } from 'lucide-vue-next'
import { studyHubApi } from '@/api/studyHub'
import type { PackageSummary } from '@/schemas/package.schema'
import { useCoursesStore } from '@/stores/courses'
import { useBreadcrumb } from '@/composables/useBreadcrumb'
import { parseApiError } from '@/utils/apiError'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppButton from '@/components/ui/AppButton.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import SelectField from '@/components/ui/SelectField.vue'
import TextField from '@/components/ui/TextField.vue'
import NotFoundView from './NotFoundView.vue'
import EnglishPerformanceView from './EnglishPerformanceView.vue'
import PackageCard from '@/components/catalog/PackageCard.vue'

const route = useRoute()
const breadcrumb = useBreadcrumb()
const coursesStore = useCoursesStore()

const course = computed(() => coursesStore.findCourse(String(route.params.course)))
const section = computed(() => coursesStore.findSection(course.value, String(route.params.section)))
const isEnglishPerformance = computed(
  () => course.value?.code.toUpperCase() === 'ENGLISH' && section.value?.id.toLowerCase() === 'performance',
)

const loading = ref(true)
const error = ref('')
const packages = ref<PackageSummary[]>([])

const search = ref('')
const difficulty = ref('')
const status = ref('')

async function load() {
  if (!course.value || !section.value || isEnglishPerformance.value) return
  loading.value = true
  error.value = ''
  try {
    packages.value = await studyHubApi.listPackages(course.value.code, section.value.id)
  } catch (e) {
    error.value = parseApiError(e, 'Failed to load practice packages.').message
  } finally {
    loading.value = false
  }
}

watch(
  () => [route.params.course, route.params.section, course.value?.code, section.value?.id],
  () => {
    search.value = ''
    difficulty.value = ''
    status.value = ''
    if (course.value && section.value) {
      document.title = `${course.value.code} ${section.value.label} · Study Hub`
      breadcrumb.set([{ label: course.value.code }, { label: section.value.label }])
      void load()
    }
  },
  { immediate: true },
)

function matchesSearch(...fields: (string | null | undefined)[]) {
  const q = search.value.trim().toLowerCase()
  if (!q) return true
  return fields.some((f) => f?.toLowerCase().includes(q))
}

const naturalCollator = new Intl.Collator(undefined, { numeric: true, sensitivity: 'base' })

function naturalPackageCompare(a: PackageSummary, b: PackageSummary): number {
  const aGen = /\bgenerated\b/i.test(a.title) ? 1 : 0
  const bGen = /\bgenerated\b/i.test(b.title) ? 1 : 0
  if (aGen !== bGen) return aGen - bGen
  const titleCmp = naturalCollator.compare(a.title, b.title)
  if (titleCmp !== 0) return titleCmp
  return naturalCollator.compare(a.id, b.id)
}

const filteredPackages = computed(() =>
  packages.value
    .filter((p) => {
      if (!matchesSearch(p.title, p.description, ...p.topics)) return false
      if (difficulty.value && p.difficulty !== difficulty.value) return false
      if (status.value === 'new' && (p.attemptCount > 0 || p.inProgressAttemptId)) return false
      if (status.value === 'in-progress' && !p.inProgressAttemptId) return false
      if (status.value === 'done' && p.attemptCount === 0) return false
      return true
    })
    .sort(naturalPackageCompare),
)

const hasFilter = computed(() => !!(search.value || difficulty.value || status.value))
function resetFilter() {
  search.value = ''
  difficulty.value = ''
  status.value = ''
}

interface PackageGroup {
  key: string
  title: string
  items: PackageSummary[]
}

const TENSE_ORDER: Record<string, number> = {
  'simple-present': 1,
  'present-continuous': 2,
  'present-perfect': 3,
  'present-perfect-continuous': 4,
  'simple-past': 5,
  'past-continuous': 6,
  'past-perfect': 7,
  'past-perfect-continuous': 8,
  'simple-future': 9,
  'future-continuous': 10,
  'future-perfect': 11,
  'future-perfect-continuous': 12,
}

function canonicalPkgId(id: string): string {
  const sep = id.indexOf('--')
  return sep >= 0 ? id.slice(sep + 2) : id
}

function tenseSortKey(pkg: PackageSummary): number {
  const cid = canonicalPkgId(pkg.id).toLowerCase()
  const m = cid.match(/^english-tenses-(.+)-(\d+)$/)
  if (!m) return 999
  const baseOrder = TENSE_ORDER[m[1]!] ?? 99
  return baseOrder * 10 + Number(m[2] ?? 0)
}

function grammarSortKey(pkg: PackageSummary): number {
  const cid = canonicalPkgId(pkg.id).toLowerCase()
  const m = cid.match(/^english-grammar-t(\d+)-p(\d+)$/)
  if (!m) return 9999
  return Number(m[1]) * 100 + Number(m[2])
}

const groupedPackages = computed<PackageGroup[] | null>(() => {
  const cCode = course.value?.code.toUpperCase()
  const secId = section.value?.id.toLowerCase()
  if (cCode !== 'ENGLISH') return null

  if (secId === 'tenses') {
    const buckets: Record<'present' | 'past' | 'future' | 'other', PackageSummary[]> = {
      present: [],
      past: [],
      future: [],
      other: [],
    }
    for (const pkg of filteredPackages.value) {
      const hay = `${canonicalPkgId(pkg.id)} ${pkg.title}`.toLowerCase()
      if (hay.includes('present')) buckets.present.push(pkg)
      else if (hay.includes('past')) buckets.past.push(pkg)
      else if (hay.includes('future')) buckets.future.push(pkg)
      else buckets.other.push(pkg)
    }
    const groups: PackageGroup[] = []
    const specs: { key: keyof typeof buckets; title: string }[] = [
      { key: 'present', title: 'Present Tenses' },
      { key: 'past', title: 'Past Tenses' },
      { key: 'future', title: 'Future Tenses' },
      { key: 'other', title: 'Other Tenses' },
    ]
    for (const s of specs) {
      const list = buckets[s.key]
      if (list.length > 0) {
        groups.push({
          key: s.key,
          title: s.title,
          items: [...list].sort((a, b) => tenseSortKey(a) - tenseSortKey(b)),
        })
      }
    }
    return groups
  }

  if (secId === 'grammar') {
    const sorted = [...filteredPackages.value].sort((a, b) => grammarSortKey(a) - grammarSortKey(b))
    const map = new Map<string, PackageGroup>()
    for (const pkg of sorted) {
      const m = pkg.title.match(/^Grammar:\s*(.+?)\s*[—–-]\s*(?:Paket|Set)\s*\d+/i)
      const label = m?.[1]?.trim() || 'Other Grammar Topics'
      const existing = map.get(label)
      if (existing) existing.items.push(pkg)
      else map.set(label, { key: label, title: label, items: [pkg] })
    }
    return Array.from(map.values())
  }

  return null
})

const subtitle = computed(() => course.value?.name ?? '')

const DIFFICULTY_OPTIONS = [
  { value: 'easy', label: 'Easy' },
  { value: 'medium', label: 'Medium' },
  { value: 'hard', label: 'Hard' },
]
const STATUS_OPTIONS = [
  { value: 'new', label: 'Not started' },
  { value: 'in-progress', label: 'In progress' },
  { value: 'done', label: 'Completed' },
]
</script>

<template>
  <NotFoundView v-if="!course || !section" />
  <EnglishPerformanceView v-else-if="isEnglishPerformance" />
  <template v-else>
    <PageHeader :title="`${course.code} — ${section.label}`" :subtitle="subtitle">
      <template #actions>
        <AppButton variant="secondary" :icon="FileUp" :to="{ name: 'import', query: { course: course.slug, section: section.id } }">
          Import Package
        </AppButton>
      </template>
    </PageHeader>

    <section class="panel filter-bar" aria-label="Filter packages">
      <TextField
        v-model="search"
        class="filter__search"
        label="Search"
        type="search"
        :left-icon="Search"
        placeholder="Title or topic…"
      />
      <SelectField v-model="difficulty" label="Difficulty" placeholder="All" :options="DIFFICULTY_OPTIONS" />
      <SelectField v-model="status" label="Status" placeholder="All" :options="STATUS_OPTIONS" />
    </section>

    <LoadingState v-if="loading" label="Loading packages…" />

    <AppAlert v-else-if="error" tone="error" title="Could not load packages">
      <p>{{ error }}</p>
      <AppButton class="retry" variant="secondary" size="sm" @click="load">Try again</AppButton>
    </AppAlert>

    <section v-else-if="packages.length === 0" class="panel">
      <EmptyState :icon="PackageOpen" :title="`No ${section.label} packages yet`">
        <template #action>
          <AppButton :icon="FileUp" :to="{ name: 'import', query: { course: course.slug, section: section.id } }">
            Import Package
          </AppButton>
        </template>
      </EmptyState>
    </section>
    <section v-else-if="filteredPackages.length === 0" class="panel">
      <EmptyState :icon="SearchX" title="No matching packages">
        <template #action>
          <AppButton variant="secondary" @click="resetFilter">Reset filters</AppButton>
        </template>
      </EmptyState>
    </section>
    <template v-else>
      <p class="t-body-sm t-secondary count">
        {{ filteredPackages.length }}/{{ packages.length }} packages
        <button v-if="hasFilter" type="button" class="link-btn" @click="resetFilter">Reset</button>
      </p>
      <div v-if="groupedPackages" class="pkg-groups">
        <section v-for="grp in groupedPackages" :key="grp.key" class="pkg-group">
          <header class="pkg-group__head">
            <h2 class="pkg-group__title">{{ grp.title }}</h2>
            <span class="pkg-group__count">
              {{ grp.items.length }} {{ grp.items.length === 1 ? 'package' : 'packages' }}
            </span>
          </header>
          <div class="pkg-grid">
            <PackageCard v-for="pkg in grp.items" :key="pkg.id" :pkg="pkg" :course-slug="course.slug" />
          </div>
        </section>
      </div>
      <div v-else class="pkg-grid">
        <PackageCard v-for="pkg in filteredPackages" :key="pkg.id" :pkg="pkg" :course-slug="course.slug" />
      </div>
    </template>
  </template>
</template>

<style scoped>
.pkg-groups {
  display: flex;
  flex-direction: column;
  gap: var(--space-10);
  margin-top: var(--space-2);
}
.pkg-group {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
.pkg-group__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding-bottom: var(--space-2);
  border-bottom: 1px solid var(--border-default);
}
.pkg-group__title {
  margin: 0;
  font-size: 16px;
  line-height: 22px;
  font-weight: 700;
  color: var(--text-primary);
}
.pkg-group__count {
  flex: none;
  padding: 2px 10px;
  border-radius: var(--radius-full);
  background: var(--bg-page);
  border: 1px solid var(--border-default);
  font-size: 12px;
  line-height: 18px;
  font-weight: 600;
  color: var(--text-secondary);
}
.pkg-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-4);
  align-items: stretch;
}
.count {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  margin-bottom: calc(var(--space-2) * -1);
}
.link-btn {
  padding: 0;
  border: 0;
  background: none;
  font-weight: 600;
  color: var(--action-primary);
  text-decoration: underline;
}
.retry {
  margin-top: var(--space-3);
}
@media (max-width: 1023px) {
  .pkg-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 640px) {
  .pkg-grid {
    grid-template-columns: minmax(0, 1fr);
  }
}
</style>
