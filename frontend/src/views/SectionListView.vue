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

const filteredPackages = computed(() =>
  packages.value.filter((p) => {
    if (!matchesSearch(p.title, p.description, ...p.topics)) return false
    if (difficulty.value && p.difficulty !== difficulty.value) return false
    if (status.value === 'new' && (p.attemptCount > 0 || p.inProgressAttemptId)) return false
    if (status.value === 'in-progress' && !p.inProgressAttemptId) return false
    if (status.value === 'done' && p.attemptCount === 0) return false
    return true
  }),
)

const hasFilter = computed(() => !!(search.value || difficulty.value || status.value))
function resetFilter() {
  search.value = ''
  difficulty.value = ''
  status.value = ''
}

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
      <div class="pkg-grid">
        <PackageCard v-for="pkg in filteredPackages" :key="pkg.id" :pkg="pkg" :course-slug="course.slug" />
      </div>
    </template>
  </template>
</template>

<style scoped>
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
