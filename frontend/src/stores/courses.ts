import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  studyHubApi,
  type CourseSectionPayload,
  type CreateCoursePayload,
  type UpdateCoursePayload,
} from '@/api/studyHub'
import type { CourseConfig, CourseSection } from '@/config/courses.config'

export const useCoursesStore = defineStore('courses', () => {
  const items = ref<CourseConfig[]>([])
  const loaded = ref(false)
  const loading = ref(false)

  const allCourses = computed(() => items.value)
  const activeCourses = computed(() => items.value.filter((c) => c.active))

  async function load(force = false) {
    if (loaded.value && !force) return items.value
    loading.value = true
    try {
      items.value = await studyHubApi.listCourses()
      loaded.value = true
      return items.value
    } finally {
      loading.value = false
    }
  }

  function reset() {
    items.value = []
    loaded.value = false
  }

  function findCourse(slugOrCode: string | undefined | null): CourseConfig | undefined {
    if (!slugOrCode) return undefined
    const key = slugOrCode.toLowerCase()
    return items.value.find((c) => c.slug === key || c.code.toLowerCase() === key)
  }

  function findSection(
    course: CourseConfig | undefined,
    sectionId: string | undefined | null,
  ): CourseSection | undefined {
    if (!course || !sectionId) return undefined
    const key = sectionId.toLowerCase()
    return course.sections.find((s) => s.id.toLowerCase() === key)
  }

  function sectionLabel(courseCode: string | undefined | null, sectionId: string | undefined | null): string {
    if (!sectionId) return ''
    const c = findCourse(courseCode)
    const sec = findSection(c, sectionId)
    if (sec) return sec.label
    if (sectionId === 'latihan-kuis') return 'Latihan Kuis'
    if (sectionId === 'latihan-uas') return 'Latihan UAS'
    if (sectionId === 'latihan-uas-materi') return 'Latihan UAS per Materi'
    if (sectionId === 'latihan-scele') return 'Latihan SCELE'
    if (sectionId === 'latihan-slide') return 'Latihan Slide'
    if (sectionId === 'worksheet') return 'Worksheet'
    if (sectionId === 'performance') return 'Performance'
    if (sectionId === 'grammar') return 'Grammar'
    if (sectionId === 'tenses') return 'Tenses'
    if (sectionId === 'structure-written') return 'Structure & Written Expression'
    if (sectionId === 'reading') return 'Reading'
    if (sectionId === 'vocabulary') return 'Academic Vocabulary'
    if (sectionId === 'writing') return 'Academic Writing'
    if (sectionId === 'tryout') return 'Tryout TOEFL'
    return sectionId.toUpperCase()
  }

  async function createCourse(payload: CreateCoursePayload) {
    const created = await studyHubApi.createCourse(payload)
    items.value = [...items.value, created]
    return created
  }

  async function updateCourse(id: string, payload: UpdateCoursePayload) {
    const updated = await studyHubApi.updateCourse(id, payload)
    items.value = items.value.map((c) => (c.id === id ? updated : c))
    return updated
  }

  async function setCourseActive(id: string, active: boolean) {
    const updated = await studyHubApi.setCourseActive(id, active)
    items.value = items.value.map((c) => (c.id === id ? updated : c))
    return updated
  }

  async function deleteCourse(id: string) {
    await studyHubApi.deleteCourse(id)
    items.value = items.value.filter((c) => c.id !== id)
  }

  return {
    items,
    loaded,
    loading,
    allCourses,
    activeCourses,
    load,
    reset,
    findCourse,
    findSection,
    sectionLabel,
    createCourse,
    updateCourse,
    setCourseActive,
    deleteCourse,
  }
})

export type { CourseSectionPayload }
