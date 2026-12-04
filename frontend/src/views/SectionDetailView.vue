<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { useCoursesStore } from '@/stores/courses'
import { studyHubApi } from '@/api/studyHub'
import type { PackageDetail } from '@/schemas/package.schema'
import { useBreadcrumb } from '@/composables/useBreadcrumb'
import { parseApiError } from '@/utils/apiError'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppButton from '@/components/ui/AppButton.vue'
import BackLink from '@/components/ui/BackLink.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import NotFoundView from './NotFoundView.vue'
import PracticePrepView from './PracticePrepView.vue'

const route = useRoute()
const breadcrumb = useBreadcrumb()
const coursesStore = useCoursesStore()

const course = computed(() => coursesStore.findCourse(String(route.params.course)))
const section = computed(() => coursesStore.findSection(course.value, String(route.params.section)))
const backTo = computed(() => ({
  name: 'section',
  params: { course: course.value?.slug, section: section.value?.id },
}))

const loading = ref(true)
const error = ref('')
const notFound = ref(false)
const pkg = ref<PackageDetail | null>(null)

async function load() {
  if (!course.value || !section.value) return
  loading.value = true
  error.value = ''
  notFound.value = false
  try {
    const id = String(route.params.packageId)
    pkg.value = await studyHubApi.getPackage(id)
    const title = pkg.value.title
    document.title = `${title} · Study Hub`
    breadcrumb.set([
      { label: course.value.code },
      { label: section.value.label, to: backTo.value },
      { label: title },
    ])
  } catch (e) {
    const info = parseApiError(e, 'Failed to load package.')
    if (info.status === 404) notFound.value = true
    else error.value = info.message
  } finally {
    loading.value = false
  }
}

watch(() => route.params.packageId, load, { immediate: true })
</script>

<template>
  <NotFoundView v-if="!course || !section || notFound" />
  <template v-else>
    <BackLink :to="backTo" :label="`Back to ${course.code} ${section.label}`" />
    <LoadingState v-if="loading" label="Loading package…" />
    <AppAlert v-else-if="error" tone="error" title="Could not load package">
      <p>{{ error }}</p>
      <AppButton class="retry" variant="secondary" size="sm" @click="load">Try again</AppButton>
    </AppAlert>

    <PracticePrepView
      v-else-if="pkg"
      :pkg="pkg"
      :course="course"
      :section="section"
    />
  </template>
</template>

<style scoped>
.retry {
  margin-top: var(--space-3);
}
</style>
