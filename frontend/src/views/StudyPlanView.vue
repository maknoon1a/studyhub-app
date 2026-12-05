<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue'
import {
  ArrowRight,
  CalendarCheck2,
  Check,
  Clock,
  GripVertical,
  Pencil,
  Plus,
  Printer,
  RotateCcw,
  Trash2,
  X,
} from 'lucide-vue-next'
import { studyHubApi, type StudyPlanItem } from '@/api/studyHub'
import type { PackageSummary } from '@/schemas/package.schema'
import { useCoursesStore } from '@/stores/courses'
import { useToast } from '@/composables/useToast'
import { parseApiError } from '@/utils/apiError'
import { persen, tanggal } from '@/utils/format'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppModal from '@/components/ui/AppModal.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import SelectField from '@/components/ui/SelectField.vue'
import StatCard from '@/components/ui/StatCard.vue'
import TextField from '@/components/ui/TextField.vue'

interface PackageSlot {
  uid: string
  course: string
  section: string
  packageId: string
}

interface PlanGroup {
  key: string
  title: string
  subtitle?: string
  showItemDate: boolean
  tone: 'error' | 'warning' | 'info' | 'success'
  targetDate?: string
  acceptsExternalDrop: boolean
  items: StudyPlanItem[]
}

interface DropTarget {
  groupKey: string
  targetItemId: string | null
  position: 'before' | 'after' | 'end'
}

const toast = useToast()
const coursesStore = useCoursesStore()

const loading = ref(true)
const error = ref('')
const saving = ref(false)
const plans = ref<StudyPlanItem[]>([])
const packages = ref<PackageSummary[]>([])

const statusFilter = ref<'all' | 'pending' | 'done'>('all')
const courseFilter = ref<string>('all')

const draggingId = ref<string | null>(null)
const draggingFromGroup = ref<string | null>(null)
const dropTarget = ref<DropTarget | null>(null)
const touchDragging = ref(false)
let saveChain: Promise<void> = Promise.resolve()
let saveSeq = 0

const modalOpen = ref(false)
const editingId = ref<string | null>(null)
const form = reactive({
  date: '',
  startTime: '',
  endTime: '',
  note: '',
})
const slots = ref<PackageSlot[]>([])

const naturalCollator = new Intl.Collator(undefined, { numeric: true, sensitivity: 'base' })

function offsetIsoDate(offsetDays: number): string {
  const d = new Date()
  d.setDate(d.getDate() + offsetDays)
  const y = d.getFullYear()
  const m = String(d.getMonth() + 1).padStart(2, '0')
  const day = String(d.getDate()).padStart(2, '0')
  return `${y}-${m}-${day}`
}

function formatGroupDateHeading(isoDate: string): string {
  const dt = new Date(`${isoDate}T00:00:00`)
  if (Number.isNaN(dt.getTime())) return isoDate
  return dt.toLocaleDateString('en-US', {
    weekday: 'short',
    month: 'short',
    day: 'numeric',
    year: 'numeric',
  })
}

function formatShortDate(isoDate: string): string {
  const dt = new Date(`${isoDate}T00:00:00`)
  if (Number.isNaN(dt.getTime())) return isoDate
  return dt.toLocaleDateString('en-US', {
    weekday: 'short',
    month: 'short',
    day: 'numeric',
  })
}

function normalizePlans(raw: unknown): StudyPlanItem[] {
  if (!Array.isArray(raw)) return []
  return raw
    .filter((item): item is Record<string, unknown> => Boolean(item && typeof item === 'object'))
    .map((item) => {
      const parsedOrder =
        typeof item.order === 'number' && Number.isFinite(item.order) ? item.order : undefined
      return {
        id: String(item.id ?? ''),
        date: String(item.date ?? ''),
        startTime: item.startTime ? String(item.startTime) : undefined,
        endTime: item.endTime ? String(item.endTime) : undefined,
        course: String(item.course ?? '').toUpperCase(),
        section: String(item.section ?? ''),
        packageId: String(item.packageId ?? ''),
        packageTitle: String(item.packageTitle ?? ''),
        note: item.note ? String(item.note) : undefined,
        done: Boolean(item.done),
        order: parsedOrder,
        createdAt: String(item.createdAt ?? new Date().toISOString()),
      }
    })
    .filter((item) => item.id && item.date && item.packageId)
}

function defaultPlanCompare(a: StudyPlanItem, b: StudyPlanItem): number {
  return (
    a.date.localeCompare(b.date) ||
    (a.startTime ?? '99:99').localeCompare(b.startTime ?? '99:99') ||
    a.createdAt.localeCompare(b.createdAt)
  )
}

function sortPlans(list: StudyPlanItem[]): StudyPlanItem[] {
  return [...list].sort((a, b) => {
    const byDate = a.date.localeCompare(b.date)
    if (byDate !== 0) return byDate
    const aHas = typeof a.order === 'number'
    const bHas = typeof b.order === 'number'
    if (aHas && bHas && a.order !== b.order) return a.order! - b.order!
    if (aHas !== bHas) return aHas ? -1 : 1
    return defaultPlanCompare(a, b)
  })
}

function sortGroupItems(items: StudyPlanItem[], groupKey: string): StudyPlanItem[] {
  const hasCustomOrder = items.some((i) => typeof i.order === 'number')
  if (!hasCustomOrder) {
    const sorted = [...items].sort(defaultPlanCompare)
    return groupKey === 'done' ? sorted.reverse() : sorted
  }
  return [...items].sort((a, b) => {
    const aHas = typeof a.order === 'number'
    const bHas = typeof b.order === 'number'
    if (aHas && bHas && a.order !== b.order) return a.order! - b.order!
    if (aHas !== bHas) return aHas ? -1 : 1
    const cmp = defaultPlanCompare(a, b)
    return groupKey === 'done' ? -cmp : cmp
  })
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    const [, prefs, pkgList] = await Promise.all([
      coursesStore.load(),
      studyHubApi.listPreferences(),
      studyHubApi.listPackages(),
    ])
    packages.value = [...pkgList].sort((a, b) => {
      const aGen = /\bgenerated\b/i.test(a.title) ? 1 : 0
      const bGen = /\bgenerated\b/i.test(b.title) ? 1 : 0
      if (aGen !== bGen) return aGen - bGen
      return naturalCollator.compare(a.title, b.title) || naturalCollator.compare(a.id, b.id)
    })
    plans.value = sortPlans(normalizePlans(prefs.study_plan))
  } catch (e) {
    error.value = parseApiError(e, 'Failed to load study plan.').message
  } finally {
    loading.value = false
  }
}

onMounted(load)

const packageMap = computed(() => {
  const map = new Map<string, PackageSummary>()
  for (const p of packages.value) map.set(p.id, p)
  return map
})

function courseSlug(code: string): string {
  return coursesStore.findCourse(code)?.slug ?? code.toLowerCase()
}

const COURSE_FILTER_OPTIONS = computed(() => [
  { value: 'all', label: 'All courses' },
  ...coursesStore.activeCourses.map((c) => ({ value: c.code, label: c.code })),
])

const STATUS_FILTER_OPTIONS = [
  { value: 'all', label: 'All statuses' },
  { value: 'pending', label: 'Pending' },
  { value: 'done', label: 'Completed' },
]

const FORM_COURSE_OPTIONS = computed(() =>
  coursesStore.activeCourses.map((c) => ({ value: c.code, label: `${c.code} — ${c.name}` })),
)

function sectionOptionsFor(courseCode: string) {
  const course = coursesStore.findCourse(courseCode)
  const isEnglish = course?.code.toUpperCase() === 'ENGLISH'
  const sections = (course?.sections ?? []).filter(
    (s) => !(isEnglish && s.id.toLowerCase() === 'performance'),
  )
  return [
    { value: 'all', label: 'All sections' },
    ...sections.map((s) => ({ value: s.id, label: s.label })),
  ]
}

function availablePackagesFor(courseCode: string, sectionId: string): PackageSummary[] {
  return packages.value.filter(
    (p) => p.course === courseCode && (sectionId === 'all' || p.section === sectionId),
  )
}

function packageOptionsFor(courseCode: string, sectionId: string) {
  return availablePackagesFor(courseCode, sectionId).map((p) => ({
    value: p.id,
    label: `[${coursesStore.sectionLabel(p.course, p.section)}] ${p.title} (${p.questionCount} Qs · ${p.suggestedMinutes} min)`,
  }))
}

function nextSlotUid(): string {
  return `slot-${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 6)}`
}

function onSlotCourseChange(slot: PackageSlot, nextCourse: string) {
  slot.course = nextCourse
  slot.section = 'all'
  const avail = availablePackagesFor(slot.course, slot.section)
  const alreadyPicked = new Set(slots.value.filter((s) => s.uid !== slot.uid).map((s) => s.packageId))
  slot.packageId = avail.find((p) => !alreadyPicked.has(p.id))?.id ?? avail[0]?.id ?? ''
}

function onSlotSectionChange(slot: PackageSlot, nextSection: string) {
  slot.section = nextSection
  const avail = availablePackagesFor(slot.course, slot.section)
  if (!avail.some((p) => p.id === slot.packageId)) {
    const alreadyPicked = new Set(slots.value.filter((s) => s.uid !== slot.uid).map((s) => s.packageId))
    slot.packageId = avail.find((p) => !alreadyPicked.has(p.id))?.id ?? avail[0]?.id ?? ''
  }
}

function addAnotherSlot() {
  const last = slots.value[slots.value.length - 1]
  const defaultCourse =
    last?.course ||
    (courseFilter.value !== 'all'
      ? courseFilter.value
      : (coursesStore.activeCourses[0]?.code ?? coursesStore.allCourses[0]?.code ?? ''))
  const defaultSection = last?.section || 'all'
  const avail = availablePackagesFor(defaultCourse, defaultSection)
  const alreadyPicked = new Set(slots.value.map((s) => s.packageId))
  const nextPkg = avail.find((p) => !alreadyPicked.has(p.id)) ?? avail[0]

  slots.value.push({
    uid: nextSlotUid(),
    course: defaultCourse,
    section: defaultSection,
    packageId: nextPkg?.id ?? '',
  })
}

function removeSlot(uid: string) {
  if (slots.value.length <= 1) return
  slots.value = slots.value.filter((s) => s.uid !== uid)
}

const validSelectedSlots = computed(() =>
  slots.value.filter((s) => s.packageId && packageMap.value.has(s.packageId)),
)

const canAddAnotherSlot = computed(() => {
  if (editingId.value) return false
  const last = slots.value[slots.value.length - 1]
  return Boolean(last && last.packageId)
})

const today = computed(() => offsetIsoDate(0))
const tomorrow = computed(() => offsetIsoDate(1))

const stats = computed(() => {
  const todayPending = plans.value.filter((p) => !p.done && p.date === today.value).length
  const upcomingPending = plans.value.filter((p) => !p.done && p.date > today.value).length
  const overduePending = plans.value.filter((p) => !p.done && p.date < today.value).length
  const doneCount = plans.value.filter((p) => p.done).length
  return { todayPending, upcomingPending, overduePending, doneCount }
})

const filteredPlans = computed(() =>
  plans.value.filter((item) => {
    if (statusFilter.value === 'pending' && item.done) return false
    if (statusFilter.value === 'done' && !item.done) return false
    if (courseFilter.value !== 'all' && item.course !== courseFilter.value) return false
    return true
  }),
)

function groupKeyForItem(item: StudyPlanItem): string {
  if (item.done) return 'done'
  if (item.date < today.value) return 'overdue'
  if (item.date === today.value) return 'today'
  if (item.date === tomorrow.value) return 'tomorrow'
  return `date-${item.date}`
}

const hasAnyCustomOrder = computed(() => plans.value.some((p) => typeof p.order === 'number'))

const groupedPlans = computed<PlanGroup[]>(() => {
  const overdue: StudyPlanItem[] = []
  const forToday: StudyPlanItem[] = []
  const forTomorrow: StudyPlanItem[] = []
  const futureByDate = new Map<string, StudyPlanItem[]>()
  const completed: StudyPlanItem[] = []

  for (const item of filteredPlans.value) {
    if (item.done) {
      completed.push(item)
    } else if (item.date < today.value) {
      overdue.push(item)
    } else if (item.date === today.value) {
      forToday.push(item)
    } else if (item.date === tomorrow.value) {
      forTomorrow.push(item)
    } else {
      const bucket = futureByDate.get(item.date)
      if (bucket) bucket.push(item)
      else futureByDate.set(item.date, [item])
    }
  }

  const groups: PlanGroup[] = []
  if (overdue.length > 0) {
    groups.push({
      key: 'overdue',
      title: 'Overdue',
      showItemDate: true,
      tone: 'error',
      acceptsExternalDrop: false,
      items: sortGroupItems(overdue, 'overdue'),
    })
  }
  if (forToday.length > 0) {
    groups.push({
      key: 'today',
      title: 'Today',
      subtitle: formatShortDate(today.value),
      showItemDate: false,
      tone: 'warning',
      targetDate: today.value,
      acceptsExternalDrop: true,
      items: sortGroupItems(forToday, 'today'),
    })
  }
  if (forTomorrow.length > 0) {
    groups.push({
      key: 'tomorrow',
      title: 'Tomorrow',
      subtitle: formatShortDate(tomorrow.value),
      showItemDate: false,
      tone: 'info',
      targetDate: tomorrow.value,
      acceptsExternalDrop: true,
      items: sortGroupItems(forTomorrow, 'tomorrow'),
    })
  }

  const sortedFutureDates = Array.from(futureByDate.keys()).sort((a, b) => a.localeCompare(b))
  for (const dateStr of sortedFutureDates) {
    const items = futureByDate.get(dateStr) ?? []
    if (items.length > 0) {
      const key = `date-${dateStr}`
      groups.push({
        key,
        title: formatGroupDateHeading(dateStr),
        showItemDate: false,
        tone: 'info',
        targetDate: dateStr,
        acceptsExternalDrop: true,
        items: sortGroupItems(items, key),
      })
    }
  }

  if (completed.length > 0) {
    groups.push({
      key: 'done',
      title: 'Completed',
      showItemDate: true,
      tone: 'success',
      acceptsExternalDrop: true,
      items: sortGroupItems(completed, 'done'),
    })
  }

  return groups
})

function formatTimeRange(item: StudyPlanItem): string {
  if (item.startTime && item.endTime) return `${item.startTime}–${item.endTime}`
  if (item.startTime) return item.startTime
  return ''
}

function openAddModal() {
  editingId.value = null
  const defaultCourse =
    courseFilter.value !== 'all'
      ? courseFilter.value
      : (coursesStore.activeCourses[0]?.code ?? coursesStore.allCourses[0]?.code ?? '')
  form.date = offsetIsoDate(0)
  form.startTime = ''
  form.endTime = ''
  form.note = ''
  const firstPkg = availablePackagesFor(defaultCourse, 'all')[0]
  slots.value = [
    {
      uid: nextSlotUid(),
      course: defaultCourse,
      section: 'all',
      packageId: firstPkg?.id ?? '',
    },
  ]
  modalOpen.value = true
}

function openEditModal(item: StudyPlanItem) {
  editingId.value = item.id
  form.date = item.date
  form.startTime = item.startTime ?? ''
  form.endTime = item.endTime ?? ''
  form.note = item.note ?? ''
  slots.value = [
    {
      uid: nextSlotUid(),
      course: item.course,
      section: item.section || 'all',
      packageId: item.packageId,
    },
  ]
  modalOpen.value = true
}

async function persistPlans(next: StudyPlanItem[], successMsg?: string) {
  saving.value = true
  try {
    const sorted = sortPlans(next)
    const seq = ++saveSeq
    await (saveChain = saveChain.then(async () => {
      await studyHubApi.putPreference('study_plan', sorted)
    }))
    if (seq === saveSeq) {
      plans.value = sorted
    }
    if (successMsg) toast.success(successMsg)
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to save study plan.').message)
  } finally {
    saving.value = false
  }
}

function persistPlansOptimistic(
  next: StudyPlanItem[],
  previous: StudyPlanItem[],
  successMsg?: string,
) {
  const sorted = sortPlans(next)
  plans.value = sorted
  if (successMsg) toast.success(successMsg)
  const seq = ++saveSeq
  saveChain = saveChain
    .then(async () => {
      await studyHubApi.putPreference('study_plan', sorted)
    })
    .catch((e) => {
      if (seq === saveSeq) {
        plans.value = previous
      }
      toast.error(parseApiError(e, 'Failed to save custom order.').message)
    })
}

function nextOrderForDate(dateStr: string): number | undefined {
  const siblings = plans.value.filter((p) => !p.done && p.date === dateStr)
  const ordered = siblings.filter((p) => typeof p.order === 'number')
  if (ordered.length === 0) return undefined
  const maxOrder = Math.max(...ordered.map((p) => p.order!))
  return maxOrder + 1
}

async function submitForm() {
  if (!form.date || validSelectedSlots.value.length === 0) return

  if (editingId.value) {
    const chosen = validSelectedSlots.value[0]!
    const pkg = packageMap.value.get(chosen.packageId)
    if (!pkg) {
      toast.error('Selected package not found.')
      return
    }
    const next = plans.value.map((p) => {
      if (p.id !== editingId.value) return p
      const dateChanged = p.date !== form.date
      return {
        ...p,
        date: form.date,
        startTime: form.startTime.trim() || undefined,
        endTime: form.endTime.trim() || undefined,
        course: pkg.course,
        section: pkg.section,
        packageId: pkg.id,
        packageTitle: pkg.title,
        note: form.note.trim() || undefined,
        order: dateChanged ? nextOrderForDate(form.date) : p.order,
      }
    })
    await persistPlans(next, 'Study plan updated.')
  } else {
    const baseMs = Date.now()
    const baseOrder = nextOrderForDate(form.date)
    const createdList: StudyPlanItem[] = validSelectedSlots.value.map((slot, index) => {
      const pkg = packageMap.value.get(slot.packageId)!
      return {
        id: `plan-${(baseMs + index).toString(36)}-${Math.random().toString(36).slice(2, 6)}`,
        date: form.date,
        startTime: form.startTime.trim() || undefined,
        endTime: form.endTime.trim() || undefined,
        course: pkg.course,
        section: pkg.section,
        packageId: pkg.id,
        packageTitle: pkg.title,
        note: form.note.trim() || undefined,
        done: false,
        order: baseOrder !== undefined ? baseOrder + index : undefined,
        createdAt: new Date(baseMs + index).toISOString(),
      }
    })
    const count = createdList.length
    await persistPlans(
      [...plans.value, ...createdList],
      count === 1 ? 'Study session added to plan.' : `${count} study sessions added to plan.`,
    )
  }
  modalOpen.value = false
}

async function toggleDone(item: StudyPlanItem) {
  const nextDone = !item.done
  let nextOrder: number | undefined
  if (nextDone) {
    const completed = plans.value.filter((p) => p.done && typeof p.order === 'number')
    if (completed.length > 0) {
      nextOrder = Math.min(...completed.map((p) => p.order!)) - 1
    }
  } else {
    nextOrder = nextOrderForDate(item.date)
  }
  const next = plans.value.map((p) =>
    p.id === item.id ? { ...p, done: nextDone, order: nextOrder } : p,
  )
  await persistPlans(next)
}

async function removePlan(item: StudyPlanItem) {
  const next = plans.value.filter((p) => p.id !== item.id)
  await persistPlans(next, 'Study session removed.')
}

function resetCustomOrder() {
  if (!hasAnyCustomOrder.value) return
  const previous = plans.value
  const next = plans.value.map((p) => ({ ...p, order: undefined }))
  persistPlansOptimistic(next, previous, 'Study plan order reset to default.')
}

function canDropIntoGroup(sourceGroupKey: string | null, group: PlanGroup): boolean {
  if (!sourceGroupKey) return false
  return sourceGroupKey === group.key || group.acceptsExternalDrop
}

function clearDragState() {
  draggingId.value = null
  draggingFromGroup.value = null
  dropTarget.value = null
  touchDragging.value = false
}

function commitDrop(target: DropTarget | null) {
  const sourceId = draggingId.value
  const sourceGroupKey = draggingFromGroup.value
  clearDragState()
  if (!sourceId || !sourceGroupKey || !target) return

  const dragged = plans.value.find((p) => p.id === sourceId)
  const targetGroup = groupedPlans.value.find((g) => g.key === target.groupKey)
  if (!dragged || !targetGroup) return
  if (!canDropIntoGroup(sourceGroupKey, targetGroup)) return

  const sameGroup = sourceGroupKey === targetGroup.key

  // Build full (unfiltered) ordered list for the target group so hidden filtered items keep relative order.
  const fullTargetBefore = sortGroupItems(
    plans.value.filter((p) => groupKeyForItem(p) === targetGroup.key),
    targetGroup.key,
  )
  const targetWithoutDragged = fullTargetBefore.filter((p) => p.id !== dragged.id)

  let insertIdx = targetWithoutDragged.length
  if (target.targetItemId && target.position !== 'end') {
    const idx = targetWithoutDragged.findIndex((p) => p.id === target.targetItemId)
    if (idx !== -1) {
      insertIdx = target.position === 'before' ? idx : idx + 1
    }
  }

  const movedItem: StudyPlanItem = sameGroup
    ? { ...dragged }
    : targetGroup.key === 'done'
      ? { ...dragged, done: true }
      : { ...dragged, date: targetGroup.targetDate!, done: false }

  const fullTargetAfter = [...targetWithoutDragged]
  fullTargetAfter.splice(insertIdx, 0, movedItem)

  // Skip no-op drop (same group and identical sequence).
  if (
    sameGroup &&
    fullTargetBefore.length === fullTargetAfter.length &&
    fullTargetBefore.every((item, i) => item.id === fullTargetAfter[i]?.id)
  ) {
    return
  }

  const updatedById = new Map<string, StudyPlanItem>()
  fullTargetAfter.forEach((item, index) => {
    updatedById.set(item.id, { ...item, order: index })
  })

  // Keep source group's custom order cleanly sequential if an item left it.
  if (!sameGroup) {
    const sourceRemaining = sortGroupItems(
      plans.value.filter((p) => p.id !== dragged.id && groupKeyForItem(p) === sourceGroupKey),
      sourceGroupKey,
    )
    if (sourceRemaining.some((p) => typeof p.order === 'number')) {
      sourceRemaining.forEach((item, index) => {
        updatedById.set(item.id, { ...item, order: index })
      })
    }
  }

  const previous = plans.value
  const next = plans.value.map((p) => updatedById.get(p.id) ?? p)

  let moveMsg: string | undefined
  if (!sameGroup) {
    moveMsg =
      targetGroup.key === 'done'
        ? 'Session moved to Completed.'
        : `Session moved to ${targetGroup.title}.`
  }

  persistPlansOptimistic(next, previous, moveMsg)
}

function onDragStart(e: DragEvent, item: StudyPlanItem, groupKey: string) {
  const targetEl = e.target as HTMLElement | null
  if (targetEl?.closest('a, button:not(.drag-handle)')) {
    e.preventDefault()
    return
  }
  draggingId.value = item.id
  draggingFromGroup.value = groupKey
  dropTarget.value = null
  if (e.dataTransfer) {
    e.dataTransfer.effectAllowed = 'move'
    e.dataTransfer.setData('text/plain', item.id)
  }
}

function onCardDragOver(e: DragEvent, item: StudyPlanItem, group: PlanGroup) {
  if (!draggingId.value) return
  if (!canDropIntoGroup(draggingFromGroup.value, group)) return
  e.preventDefault()
  e.stopPropagation()
  if (e.dataTransfer) {
    e.dataTransfer.dropEffect = 'move'
  }
  if (item.id === draggingId.value) {
    dropTarget.value = null
    return
  }
  const rect = (e.currentTarget as HTMLElement).getBoundingClientRect()
  const position: 'before' | 'after' = e.clientY < rect.top + rect.height / 2 ? 'before' : 'after'
  if (
    dropTarget.value?.groupKey !== group.key ||
    dropTarget.value?.targetItemId !== item.id ||
    dropTarget.value?.position !== position
  ) {
    dropTarget.value = { groupKey: group.key, targetItemId: item.id, position }
  }
}

function onGroupDragOver(e: DragEvent, group: PlanGroup) {
  if (!draggingId.value) return
  if (!canDropIntoGroup(draggingFromGroup.value, group)) return
  e.preventDefault()
  if (e.dataTransfer) {
    e.dataTransfer.dropEffect = 'move'
  }
  if (dropTarget.value?.groupKey !== group.key || dropTarget.value?.position !== 'end') {
    dropTarget.value = { groupKey: group.key, targetItemId: null, position: 'end' }
  }
}

function onGroupDragLeave(e: DragEvent, groupKey: string) {
  const container = e.currentTarget as HTMLElement | null
  const related = e.relatedTarget as Node | null
  if (container && related && container.contains(related)) return
  if (dropTarget.value?.groupKey === groupKey) {
    dropTarget.value = null
  }
}

function onCardDrop(e: DragEvent, item: StudyPlanItem, group: PlanGroup) {
  e.preventDefault()
  e.stopPropagation()
  if (!draggingId.value || !canDropIntoGroup(draggingFromGroup.value, group)) {
    clearDragState()
    return
  }
  if (item.id === draggingId.value) {
    clearDragState()
    return
  }
  const rect = (e.currentTarget as HTMLElement).getBoundingClientRect()
  const position: 'before' | 'after' = e.clientY < rect.top + rect.height / 2 ? 'before' : 'after'
  commitDrop({ groupKey: group.key, targetItemId: item.id, position })
}

function onGroupDrop(e: DragEvent, group: PlanGroup) {
  e.preventDefault()
  if (!draggingId.value || !canDropIntoGroup(draggingFromGroup.value, group)) {
    clearDragState()
    return
  }
  const target =
    dropTarget.value && dropTarget.value.groupKey === group.key
      ? dropTarget.value
      : { groupKey: group.key, targetItemId: null, position: 'end' as const }
  commitDrop(target)
}

function onDragEnd() {
  clearDragState()
}

function onHandleTouchStart(e: TouchEvent, item: StudyPlanItem, groupKey: string) {
  if (e.touches.length !== 1) return
  touchDragging.value = true
  draggingId.value = item.id
  draggingFromGroup.value = groupKey
  dropTarget.value = null
}

function onHandleTouchMove(e: TouchEvent) {
  if (!touchDragging.value || !draggingId.value || e.touches.length !== 1) return
  e.preventDefault()
  const touch = e.touches[0]!
  const el = document.elementFromPoint(touch.clientX, touch.clientY) as HTMLElement | null
  if (!el) return

  const cardEl = el.closest('[data-plan-id]') as HTMLElement | null
  if (cardEl) {
    const targetId = cardEl.dataset.planId ?? ''
    const groupKey = cardEl.dataset.groupKey ?? ''
    const group = groupedPlans.value.find((g) => g.key === groupKey)
    if (!group || !canDropIntoGroup(draggingFromGroup.value, group)) {
      dropTarget.value = null
      return
    }
    if (targetId === draggingId.value) {
      dropTarget.value = null
      return
    }
    const rect = cardEl.getBoundingClientRect()
    const position: 'before' | 'after' =
      touch.clientY < rect.top + rect.height / 2 ? 'before' : 'after'
    dropTarget.value = { groupKey, targetItemId: targetId, position }
    return
  }

  const groupEl = el.closest('[data-group-container]') as HTMLElement | null
  if (groupEl) {
    const groupKey = groupEl.dataset.groupContainer ?? ''
    const group = groupedPlans.value.find((g) => g.key === groupKey)
    if (group && canDropIntoGroup(draggingFromGroup.value, group)) {
      dropTarget.value = { groupKey, targetItemId: null, position: 'end' }
      return
    }
  }
  dropTarget.value = null
}

function onHandleTouchEnd() {
  if (!touchDragging.value) return
  commitDrop(dropTarget.value)
}

function onHandleKeydown(e: KeyboardEvent, item: StudyPlanItem, group: PlanGroup) {
  if (e.key !== 'ArrowUp' && e.key !== 'ArrowDown') return
  e.preventDefault()
  const visibleIdx = group.items.findIndex((i) => i.id === item.id)
  if (visibleIdx === -1) return
  const neighborIdx = e.key === 'ArrowUp' ? visibleIdx - 1 : visibleIdx + 1
  const neighbor = group.items[neighborIdx]
  if (!neighbor) return

  draggingId.value = item.id
  draggingFromGroup.value = group.key
  commitDrop({
    groupKey: group.key,
    targetItemId: neighbor.id,
    position: e.key === 'ArrowUp' ? 'before' : 'after',
  })
}
</script>

<template>
  <PageHeader title="Study Plan" subtitle="Schedule your practice sessions and stay on pace for exam day.">
    <template #actions>
      <AppButton
        v-if="plans.length > 0"
        variant="secondary"
        :icon="Printer"
        :to="{
          name: 'print-study-plan',
          query: {
            ...(courseFilter !== 'all' ? { course: courseFilter } : {}),
            ...(statusFilter !== 'all' ? { status: statusFilter } : {}),
          },
        }"
      >
        Print Checklist
      </AppButton>
      <AppButton :icon="Plus" @click="openAddModal">Add Session</AppButton>
    </template>
  </PageHeader>

  <LoadingState v-if="loading" label="Loading study plan…" />
  <AppAlert v-else-if="error" tone="error" title="Could not load study plan">
    <p>{{ error }}</p>
    <AppButton class="retry" variant="secondary" size="sm" @click="load">Try again</AppButton>
  </AppAlert>

  <template v-else>
    <!-- Summary cards -->
    <section class="cards" aria-label="Study plan summary">
      <StatCard
        label="Due Today"
        :value="String(stats.todayPending)"
        :caption="stats.overduePending > 0 ? `${stats.overduePending} overdue` : 'on track'"
      />
      <StatCard
        label="Upcoming"
        :value="String(stats.upcomingPending)"
        caption="scheduled sessions"
      />
      <StatCard
        label="Completed"
        :value="String(stats.doneCount)"
        :caption="`of ${plans.length} planned`"
      />
    </section>

    <!-- Filter bar -->
    <section class="panel filter-bar" aria-label="Filter study plans">
      <SelectField v-model="courseFilter" label="Course" :options="COURSE_FILTER_OPTIONS" />
      <SelectField v-model="statusFilter" label="Status" :options="STATUS_FILTER_OPTIONS" />
    </section>

    <!-- Drag hint + optional Reset order -->
    <div v-if="groupedPlans.length > 0 && plans.length > 1" class="reorder-bar">
      <span class="reorder-bar__hint">
        <GripVertical :size="14" :stroke-width="2" aria-hidden="true" />
        Drag cards to customize order or move across dates
      </span>
      <button
        v-if="hasAnyCustomOrder"
        type="button"
        class="reorder-bar__reset"
        @click="resetCustomOrder"
      >
        <RotateCcw :size="13" :stroke-width="2" aria-hidden="true" />
        Reset order
      </button>
    </div>

    <!-- Empty state -->
    <section v-if="groupedPlans.length === 0" class="panel empty-state">
      <CalendarCheck2 :size="32" :stroke-width="1.5" class="empty-state__icon" aria-hidden="true" />
      <p class="t-h4">No study sessions planned yet</p>
      <p class="t-body-sm t-secondary">
        Pick a date, time window, and one or more practice packages to build a focused study schedule.
      </p>
      <AppButton :icon="Plus" @click="openAddModal">Create First Session</AppButton>
    </section>

    <!-- Grouped schedule list: Overdue, Today, Tomorrow, each planned date, Completed -->
    <div v-else class="plan-groups">
      <section
        v-for="group in groupedPlans"
        :key="group.key"
        :data-group-container="group.key"
        class="plan-group"
        :class="{
          'plan-group--drop-active':
            Boolean(draggingId) &&
            dropTarget?.groupKey === group.key &&
            draggingFromGroup !== group.key &&
            group.acceptsExternalDrop,
        }"
        @dragover="onGroupDragOver($event, group)"
        @dragleave="onGroupDragLeave($event, group.key)"
        @drop="onGroupDrop($event, group)"
      >
        <header class="plan-group__head">
          <div class="plan-group__titles">
            <h2 class="t-h4">{{ group.title }}</h2>
            <span v-if="group.subtitle" class="plan-group__sub">{{ group.subtitle }}</span>
          </div>
          <AppBadge
            :tone="group.tone"
            :label="`${group.items.length} ${group.items.length === 1 ? 'session' : 'sessions'}`"
          />
        </header>

        <TransitionGroup
          name="plan-list"
          tag="ul"
          class="plan-list"
          :class="{
            'plan-list--drop-end':
              Boolean(draggingId) &&
              dropTarget?.groupKey === group.key &&
              dropTarget?.position === 'end',
          }"
        >
          <li
            v-for="item in group.items"
            :key="item.id"
            :data-plan-id="item.id"
            :data-group-key="group.key"
            class="panel plan-card"
            :class="{
              'plan-card--done': item.done,
              'plan-card--dragging': draggingId === item.id,
              'plan-card--drop-before':
                dropTarget?.groupKey === group.key &&
                dropTarget?.targetItemId === item.id &&
                dropTarget?.position === 'before',
              'plan-card--drop-after':
                dropTarget?.groupKey === group.key &&
                dropTarget?.targetItemId === item.id &&
                dropTarget?.position === 'after',
            }"
            draggable="true"
            @dragstart="onDragStart($event, item, group.key)"
            @dragover="onCardDragOver($event, item, group)"
            @drop="onCardDrop($event, item, group)"
            @dragend="onDragEnd"
          >
            <button
              type="button"
              class="drag-handle"
              :aria-label="`Drag to reorder ${packageMap.get(item.packageId)?.title ?? item.packageTitle}. Use Up or Down arrow keys to move.`"
              title="Drag to reorder (or press ↑ / ↓)"
              @keydown="onHandleKeydown($event, item, group)"
              @touchstart="onHandleTouchStart($event, item, group.key)"
              @touchmove="onHandleTouchMove($event)"
              @touchend="onHandleTouchEnd"
              @touchcancel="onHandleTouchEnd"
            >
              <GripVertical :size="16" :stroke-width="2" aria-hidden="true" />
            </button>

            <button
              type="button"
              class="check-btn"
              :class="{ 'check-btn--checked': item.done }"
              :aria-label="item.done ? 'Mark as pending' : 'Mark as completed'"
              :aria-pressed="item.done"
              :disabled="saving"
              @click="toggleDone(item)"
            >
              <Check v-if="item.done" :size="14" :stroke-width="2.5" aria-hidden="true" />
            </button>

            <div class="plan-card__body">
              <div class="plan-card__meta">
                <span v-if="group.showItemDate || formatTimeRange(item)" class="plan-card__when">
                  <Clock :size="13" :stroke-width="2" aria-hidden="true" />
                  <template v-if="group.showItemDate">{{ tanggal(`${item.date}T00:00:00`) }}</template>
                  <template v-if="group.showItemDate && formatTimeRange(item)"> · </template>
                  <template v-if="formatTimeRange(item)">{{ formatTimeRange(item) }}</template>
                </span>
                <AppBadge
                  tone="outline"
                  :label="`${item.course} · ${coursesStore.sectionLabel(item.course, item.section)}`"
                />
                <AppBadge
                  v-if="packageMap.get(item.packageId)?.bestScorePercent !== null && packageMap.get(item.packageId)?.bestScorePercent !== undefined"
                  tone="success"
                  :label="`Best ${persen(packageMap.get(item.packageId)!.bestScorePercent)}`"
                />
              </div>

              <p class="plan-card__title">{{ packageMap.get(item.packageId)?.title ?? item.packageTitle }}</p>

              <p class="t-caption t-secondary">
                <template v-if="packageMap.get(item.packageId)">
                  {{ packageMap.get(item.packageId)!.questionCount }} questions ·
                  {{ packageMap.get(item.packageId)!.suggestedMinutes }} min
                </template>
                <template v-if="item.note">
                  <template v-if="packageMap.get(item.packageId)"> · </template>{{ item.note }}
                </template>
              </p>
            </div>

            <div class="plan-card__actions">
              <AppButton
                v-if="packageMap.get(item.packageId)"
                size="sm"
                :variant="item.done ? 'secondary' : 'primary'"
                :right-icon="ArrowRight"
                :to="{
                  name: 'section-detail',
                  params: {
                    course: courseSlug(item.course),
                    section: packageMap.get(item.packageId)!.section,
                    packageId: item.packageId,
                  },
                }"
              >
                {{ item.done ? 'Open' : 'Start' }}
              </AppButton>
              <button
                type="button"
                class="icon-btn"
                aria-label="Edit session"
                :disabled="saving"
                @click="openEditModal(item)"
              >
                <Pencil :size="15" :stroke-width="1.75" />
              </button>
              <button
                type="button"
                class="icon-btn icon-btn--danger"
                aria-label="Delete session"
                :disabled="saving"
                @click="removePlan(item)"
              >
                <Trash2 :size="15" :stroke-width="1.75" />
              </button>
            </div>
          </li>
        </TransitionGroup>
      </section>
    </div>

    <!-- Add / Edit Study Plan Modal -->
    <AppModal
      v-model:open="modalOpen"
      size="lg"
      :title="editingId ? 'Edit Study Session' : 'Add Study Session'"
      :description="
        editingId
          ? 'Update the date, time window, or target practice package for this session.'
          : 'Choose a date and select one or more practice packages you plan to attempt.'
      "
      :busy="saving"
    >
      <div class="plan-form">
        <div class="plan-form__row plan-form__row--3">
          <TextField v-model="form.date" label="Date" type="date" required />
          <TextField v-model="form.startTime" label="Start time" type="time" optional />
          <TextField v-model="form.endTime" label="End time" type="time" optional />
        </div>

        <div class="slots-stack">
          <div
            v-for="(slot, idx) in slots"
            :key="slot.uid"
            class="slot-card"
            :class="{ 'slot-card--multi': slots.length > 1 }"
          >
            <div v-if="slots.length > 1" class="slot-card__head">
              <span class="slot-card__num">Package {{ idx + 1 }}</span>
              <button
                type="button"
                class="slot-card__remove"
                :aria-label="`Remove package ${idx + 1}`"
                :disabled="saving"
                @click="removeSlot(slot.uid)"
              >
                <X :size="14" :stroke-width="2" aria-hidden="true" />
                Remove
              </button>
            </div>

            <div class="plan-form__row">
              <SelectField
                :model-value="slot.course"
                label="Course"
                :options="FORM_COURSE_OPTIONS"
                @update:model-value="onSlotCourseChange(slot, String($event))"
              />
              <SelectField
                :model-value="slot.section"
                label="Section filter"
                :options="sectionOptionsFor(slot.course)"
                @update:model-value="onSlotSectionChange(slot, String($event))"
              />
            </div>

            <SelectField
              v-model="slot.packageId"
              label="Practice package"
              :options="packageOptionsFor(slot.course, slot.section)"
              :disabled="packageOptionsFor(slot.course, slot.section).length === 0"
            />
            <p
              v-if="packageOptionsFor(slot.course, slot.section).length === 0"
              class="t-caption t-secondary"
            >
              No packages found in this course or section yet.
            </p>
          </div>

          <button
            v-if="canAddAnotherSlot"
            type="button"
            class="add-slot-btn"
            :disabled="saving"
            @click="addAnotherSlot"
          >
            <Plus :size="15" :stroke-width="2.2" aria-hidden="true" />
            Add another package
          </button>
        </div>

        <TextField
          v-model="form.note"
          label="Goal / notes (optional)"
          placeholder="e.g., Target ≥ 80%, focus on timed practice"
        />
      </div>

      <template #footer>
        <AppButton variant="secondary" :disabled="saving" @click="modalOpen = false">
          Cancel
        </AppButton>
        <AppButton
          :loading="saving"
          loading-text="Saving…"
          :disabled="!form.date || validSelectedSlots.length === 0"
          @click="submitForm"
        >
          {{
            editingId
              ? 'Save Changes'
              : validSelectedSlots.length > 1
                ? `Add ${validSelectedSlots.length} Sessions`
                : 'Add Session'
          }}
        </AppButton>
      </template>
    </AppModal>
  </template>
</template>

<style scoped>
.cards {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-4);
}
.filter-bar {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
  padding: var(--space-4) var(--space-5);
}
.reorder-bar {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-2);
  padding: 0 2px;
}
.reorder-bar__hint {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  font-size: 12.5px;
  font-weight: 500;
  color: var(--text-tertiary);
}
.reorder-bar__reset {
  display: inline-flex;
  align-items: center;
  gap: 5px;
  padding: 4px 10px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  color: var(--text-secondary);
  font-size: 12px;
  font-weight: 600;
  cursor: pointer;
  transition: border-color 140ms ease, color 140ms ease, background-color 140ms ease;
}
.reorder-bar__reset:hover {
  border-color: var(--border-strong);
  color: var(--text-primary);
  background: var(--bg-sunken);
}
.empty-state {
  display: flex;
  flex-direction: column;
  align-items: center;
  text-align: center;
  gap: var(--space-3);
  padding: var(--space-10) var(--space-6);
}
.empty-state__icon {
  color: var(--text-tertiary);
}
.plan-groups {
  display: flex;
  flex-direction: column;
  gap: var(--space-8);
}
.plan-group {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  border-radius: var(--radius-lg);
  transition: background-color 150ms ease, box-shadow 150ms ease;
}
.plan-group--drop-active {
  background: var(--action-primary-subtle);
  box-shadow: 0 0 0 8px var(--action-primary-subtle);
}
.plan-group__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-3);
  padding-bottom: var(--space-2);
  border-bottom: 1px solid var(--border-default);
}
.plan-group__titles {
  display: flex;
  align-items: baseline;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.plan-group__sub {
  font-size: 13px;
  font-weight: 500;
  color: var(--text-tertiary);
}
.plan-list {
  position: relative;
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}
.plan-list--drop-end::after {
  content: '';
  display: block;
  height: 3px;
  border-radius: 999px;
  background: var(--action-primary);
}
.plan-list-move {
  transition: transform 180ms cubic-bezier(0.22, 1, 0.36, 1);
}
.plan-card {
  position: relative;
  display: flex;
  align-items: center;
  gap: var(--space-3);
  padding: var(--space-4) var(--space-5) var(--space-4) var(--space-3);
  cursor: grab;
  transition: border-color 140ms ease, box-shadow 140ms ease, opacity 140ms ease;
}
.plan-card:hover {
  border-color: var(--border-strong);
}
.plan-card:active {
  cursor: grabbing;
}
.plan-card--done {
  opacity: 0.72;
}
.plan-card--done .plan-card__title {
  text-decoration: line-through;
  color: var(--text-secondary);
}
.plan-card--dragging {
  opacity: 0.42;
  border-style: dashed;
  border-color: var(--action-primary);
}
.plan-card--drop-before::before,
.plan-card--drop-after::after {
  content: '';
  position: absolute;
  left: 6px;
  right: 6px;
  height: 3px;
  border-radius: 999px;
  background: var(--action-primary);
  pointer-events: none;
  z-index: 2;
}
.plan-card--drop-before::before {
  top: -8px;
}
.plan-card--drop-after::after {
  bottom: -8px;
}
.drag-handle {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 28px;
  height: 32px;
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  color: var(--text-tertiary);
  cursor: grab;
  touch-action: none;
  transition: color 140ms ease, background-color 140ms ease;
}
.drag-handle:hover,
.drag-handle:focus-visible {
  color: var(--text-primary);
  background: var(--bg-sunken);
  outline: none;
}
.drag-handle:focus-visible {
  box-shadow: 0 0 0 2px var(--action-primary);
}
.drag-handle:active {
  cursor: grabbing;
}
.check-btn {
  flex: none;
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 24px;
  height: 24px;
  border-radius: 6px;
  border: 2px solid var(--border-strong);
  background: var(--bg-surface);
  color: #ffffff;
  transition: background 140ms ease, border-color 140ms ease;
}
.check-btn:hover {
  border-color: var(--action-primary);
}
.check-btn--checked {
  background: var(--success);
  border-color: var(--success);
}
.plan-card__body {
  flex: 1 1 auto;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: 4px;
}
.plan-card__meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: 8px;
}
.plan-card__when {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  font-size: 12px;
  font-weight: 600;
  color: var(--text-secondary);
}
.plan-card__title {
  font-size: 15px;
  line-height: 22px;
  font-weight: 700;
  color: var(--text-primary);
}
.plan-card__actions {
  flex: none;
  display: flex;
  align-items: center;
  gap: var(--space-2);
}
.icon-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  width: 34px;
  height: 34px;
  border-radius: var(--radius-md);
  border: 1px solid var(--border-default);
  background: var(--bg-surface);
  color: var(--text-secondary);
}
.icon-btn:hover {
  border-color: var(--border-strong);
  color: var(--text-primary);
}
.icon-btn--danger:hover {
  border-color: var(--error);
  background: var(--error-subtle);
  color: var(--error);
}
.plan-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-4);
}
.plan-form__row {
  display: grid;
  grid-template-columns: repeat(2, minmax(0, 1fr));
  gap: var(--space-4);
  align-items: end;
}
.plan-form__row--3 {
  grid-template-columns: 1.25fr 1fr 1fr;
}
.slots-stack {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  max-height: 380px;
  overflow-y: auto;
  padding-right: 2px;
}
.slot-card {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}
.slot-card--multi {
  padding: var(--space-3) var(--space-4);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.slot-card__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
}
.slot-card__num {
  font-size: 12px;
  font-weight: 700;
  text-transform: uppercase;
  letter-spacing: 0.04em;
  color: var(--action-primary);
}
.slot-card__remove {
  display: inline-flex;
  align-items: center;
  gap: 4px;
  padding: 2px 8px;
  border: 0;
  border-radius: var(--radius-sm);
  background: transparent;
  font-size: 12px;
  font-weight: 600;
  color: var(--error);
}
.slot-card__remove:hover {
  background: var(--error-subtle);
}
.add-slot-btn {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: var(--space-2);
  width: 100%;
  min-height: 38px;
  padding: 0 var(--space-3);
  border: 1px dashed var(--action-primary);
  border-radius: var(--radius-md);
  background: var(--action-primary-subtle);
  color: var(--action-primary);
  font-size: 13px;
  font-weight: 600;
  transition: background-color 140ms ease, border-color 140ms ease;
}
.add-slot-btn:hover {
  background: #e2ebf6;
  border-color: var(--action-primary-hover);
  color: var(--action-primary-hover);
}
.retry {
  margin-top: var(--space-3);
}

@media (max-width: 820px) {
  .cards {
    grid-template-columns: 1fr;
  }
  .filter-bar {
    grid-template-columns: 1fr;
  }
  .plan-card {
    flex-wrap: wrap;
    align-items: flex-start;
  }
  .plan-card__actions {
    width: 100%;
    justify-content: flex-end;
  }
  .plan-form__row,
  .plan-form__row--3 {
    grid-template-columns: 1fr;
  }
}
</style>
