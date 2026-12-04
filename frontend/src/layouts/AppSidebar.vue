<script setup lang="ts">
import { computed, ref, watch } from 'vue'
import { RouterLink, useRoute } from 'vue-router'
import { ChevronDown, Plus, X } from 'lucide-vue-next'
import LogoMark from '@/components/ui/LogoMark.vue'
import { buildNavigation, type NavItem } from '@/navigation/menu'
import { useAuthStore } from '@/stores/auth'
import { useCoursesStore } from '@/stores/courses'

const props = defineProps<{ id: string; drawerOpen: boolean }>()
const emit = defineEmits<{ close: [] }>()

const route = useRoute()
const auth = useAuthStore()
const coursesStore = useCoursesStore()
const nav = computed(() => buildNavigation(coursesStore.activeCourses, Boolean(auth.user?.owner)))

// Active course/section comes from route params, or from meta.navKey on take/result pages.
const activeKey = computed(() => {
  if (typeof route.meta.navKey === 'string') return route.meta.navKey
  const course = route.params.course
  const section = route.params.section
  if (typeof course === 'string' && typeof section === 'string') return `${course}/${section}`
  return String(route.name ?? '')
})

function isActive(item: NavItem) {
  return activeKey.value === item.key
}

const activeGroup = computed(() => activeKey.value.split('/')[0] ?? '')
const expanded = ref<string[]>([])

function isOpen(key: string) {
  return expanded.value.includes(key)
}
function toggle(key: string) {
  expanded.value = isOpen(key) ? expanded.value.filter((k) => k !== key) : [...expanded.value, key]
}

// The group holding the active page opens automatically.
watch(
  [activeGroup, () => nav.value.courses],
  ([key, groups]) => {
    if (key && groups.some((g) => g.key === key) && !isOpen(key)) toggle(key)
  },
  { immediate: true },
)

function panelId(key: string) {
  return `${props.id}-grup-${key}`
}
</script>

<template>
  <aside :id="id" class="sidebar" :class="{ 'sidebar--open': drawerOpen }" aria-label="Main menu">
    <div class="sidebar__head">
      <LogoMark />
      <button type="button" class="sidebar__close" aria-label="Close menu" @click="emit('close')">
        <X :size="20" :stroke-width="1.75" aria-hidden="true" />
      </button>
    </div>
    <nav class="sidebar__nav">
      <RouterLink
        v-for="item in nav.top"
        :key="item.key"
        :to="item.to"
        class="sidebar__item sidebar__flat"
        :class="{ 'sidebar__item--active': isActive(item) }"
        :aria-current="isActive(item) ? 'page' : undefined"
        @click="emit('close')"
      >
        <component :is="item.icon" :size="20" :stroke-width="1.75" aria-hidden="true" />
        <span>{{ item.label }}</span>
      </RouterLink>

      <div class="sidebar__heading-row">
        <p class="sidebar__heading">Courses</p>
        <RouterLink
          :to="{ name: 'settings', query: { addCourse: '1' } }"
          class="sidebar__add-pill"
          title="Add course or browse built-in catalog"
          @click="emit('close')"
        >
          <Plus :size="13" :stroke-width="2.25" aria-hidden="true" />
          <span>Add</span>
        </RouterLink>
      </div>

      <div v-if="nav.courses.length === 0" class="sidebar__empty">
        <p class="sidebar__empty-text">
          No courses yet. Install built-in courses or create your own.
        </p>
        <RouterLink
          :to="{ name: 'settings', query: { addCourse: '1' } }"
          class="sidebar__add-cta"
          @click="emit('close')"
        >
          <Plus :size="16" :stroke-width="2" aria-hidden="true" />
          <span>Add Course</span>
        </RouterLink>
      </div>

      <div v-for="group in nav.courses" :key="group.key" class="sidebar__group">
        <h2 class="sidebar__group-label">
          <button
            type="button"
            class="sidebar__toggle"
            :class="{ 'sidebar__toggle--current': activeGroup === group.key }"
            :aria-expanded="isOpen(group.key)"
            :aria-controls="panelId(group.key)"
            :title="group.caption"
            @click="toggle(group.key)"
          >
            <span class="sidebar__toggle-text">{{ group.label }}</span>
            <ChevronDown class="sidebar__chevron" :size="18" :stroke-width="1.75" aria-hidden="true" />
          </button>
        </h2>
        <div
          :id="panelId(group.key)"
          class="sidebar__panel"
          :class="{ 'sidebar__panel--open': isOpen(group.key) }"
          :inert="!isOpen(group.key)"
        >
          <ul class="sidebar__list sidebar__list--nested">
            <li v-for="item in group.items" :key="item.key">
              <RouterLink
                :to="item.to"
                class="sidebar__item"
                :class="{ 'sidebar__item--active': isActive(item) }"
                :aria-current="isActive(item) ? 'page' : undefined"
                @click="emit('close')"
              >
                <component :is="item.icon" :size="20" :stroke-width="1.75" aria-hidden="true" />
                <span>{{ item.label }}</span>
              </RouterLink>
            </li>
          </ul>
        </div>
      </div>

      <RouterLink
        v-if="nav.courses.length > 0"
        :to="{ name: 'settings', query: { addCourse: '1' } }"
        class="sidebar__add-row"
        @click="emit('close')"
      >
        <Plus :size="16" :stroke-width="2" aria-hidden="true" />
        <span>Add Course</span>
      </RouterLink>

      <div class="sidebar__divider" role="presentation" />

      <RouterLink
        v-for="item in nav.bottom"
        :key="item.key"
        :to="item.to"
        class="sidebar__item sidebar__flat"
        :class="{ 'sidebar__item--active': isActive(item) }"
        :aria-current="isActive(item) ? 'page' : undefined"
        @click="emit('close')"
      >
        <component :is="item.icon" :size="20" :stroke-width="1.75" aria-hidden="true" />
        <span>{{ item.label }}</span>
      </RouterLink>
    </nav>
  </aside>
</template>

<style scoped>
.sidebar {
  display: flex;
  flex-direction: column;
  width: var(--sidebar-width);
  height: 100dvh;
  padding: var(--space-5) var(--space-3);
  background: var(--bg-surface);
  border-right: 1px solid var(--border-default);
  overflow-y: auto;
}
.sidebar__head {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  padding: 0 0 var(--space-3) var(--space-3);
}
.sidebar__head > :first-child {
  min-width: 0;
}
.sidebar__close {
  display: none;
}
.sidebar__nav {
  display: flex;
  flex-direction: column;
  gap: 2px;
}
.sidebar__heading-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  margin: var(--space-4) 0 var(--space-1);
  padding: 0 var(--space-2) 0 var(--space-3);
}
.sidebar__heading {
  margin: 0;
  font-size: 12px;
  line-height: 16px;
  font-weight: 600;
  letter-spacing: 0.6px;
  text-transform: uppercase;
  color: var(--text-tertiary);
}
.sidebar__add-pill {
  display: inline-flex;
  align-items: center;
  gap: 3px;
  padding: 3px 8px;
  border: 1px solid var(--border-default);
  border-radius: var(--radius-full);
  background: var(--bg-page);
  font-size: 11px;
  line-height: 14px;
  font-weight: 600;
  color: var(--text-secondary);
  text-decoration: none;
  transition:
    border-color 120ms ease,
    background-color 120ms ease,
    color 120ms ease;
}
.sidebar__add-pill:hover {
  border-color: var(--action-primary);
  background: var(--action-primary-subtle);
  color: var(--action-primary);
}
.sidebar__add-row {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  margin: var(--space-1) var(--space-2) 0;
  padding: var(--space-2) var(--space-3);
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius-md);
  font-size: 13px;
  line-height: 18px;
  font-weight: 600;
  color: var(--text-secondary);
  text-decoration: none;
  transition:
    border-color 120ms ease,
    background-color 120ms ease,
    color 120ms ease;
}
.sidebar__add-row:hover {
  border-color: var(--action-primary);
  background: var(--action-primary-subtle);
  color: var(--action-primary);
}
.sidebar__empty {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  margin: var(--space-1) var(--space-2) var(--space-2);
  padding: var(--space-3);
  border: 1px dashed var(--border-strong);
  border-radius: var(--radius-md);
  background: var(--bg-page);
}
.sidebar__empty-text {
  margin: 0;
  font-size: 12px;
  line-height: 17px;
  color: var(--text-tertiary);
}
.sidebar__add-cta {
  display: inline-flex;
  align-items: center;
  justify-content: center;
  gap: 6px;
  min-height: 36px;
  padding: 0 var(--space-3);
  border-radius: var(--radius-md);
  background: var(--action-primary);
  color: #ffffff;
  font-size: 13px;
  font-weight: 600;
  text-decoration: none;
}
.sidebar__add-cta:hover {
  opacity: 0.92;
}
.sidebar__divider {
  height: 1px;
  margin: var(--space-3) var(--space-3);
  background: var(--divider);
}
.sidebar__group-label {
  margin: 0;
}
.sidebar__toggle {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  width: 100%;
  min-height: 44px;
  padding: var(--space-2) var(--space-3);
  border: 0;
  border-radius: var(--radius-md);
  background: transparent;
  font-family: inherit;
  font-size: 15px;
  line-height: 22px;
  font-weight: 700;
  text-align: left;
  color: var(--text-primary);
  cursor: pointer;
}
.sidebar__toggle-text {
  min-width: 0;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.sidebar__toggle--current {
  color: var(--action-primary);
}
.sidebar__toggle:hover {
  background: var(--bg-page);
}
.sidebar__toggle:active {
  background: var(--bg-sunken);
}
.sidebar__toggle:focus-visible {
  outline: 2px solid var(--focus-ring);
  outline-offset: -2px;
}
.sidebar__chevron {
  flex: none;
  color: var(--text-tertiary);
  transition: transform 200ms ease;
}
.sidebar__toggle[aria-expanded='true'] .sidebar__chevron {
  transform: rotate(180deg);
}
.sidebar__panel {
  display: grid;
  grid-template-rows: 0fr;
  visibility: hidden;
  transition:
    grid-template-rows 200ms ease,
    visibility 0s linear 200ms;
}
.sidebar__panel--open {
  grid-template-rows: 1fr;
  visibility: visible;
  transition: grid-template-rows 200ms ease;
}
.sidebar__panel > .sidebar__list {
  min-height: 0;
  overflow: hidden;
}
.sidebar__list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  margin: 0;
  padding: 0;
  list-style: none;
}
.sidebar__list--nested {
  margin-left: var(--space-4);
  padding-left: var(--space-2);
}
.sidebar__item {
  position: relative;
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-height: 44px;
  padding: var(--space-2) var(--space-3);
  border-radius: var(--radius-md);
  font-size: 15px;
  line-height: 22px;
  font-weight: 600;
  color: var(--text-secondary);
  text-decoration: none;
}
.sidebar__item svg {
  flex: none;
}
.sidebar__item:hover {
  background: var(--bg-page);
  color: var(--text-primary);
}
.sidebar__item:active {
  background: var(--bg-sunken);
}
.sidebar__item:focus-visible {
  outline: 2px solid var(--focus-ring);
  outline-offset: -2px;
}
.sidebar__item--active,
.sidebar__item--active:hover {
  background: var(--action-primary-subtle);
  color: var(--text-on-primary-subtle);
}
.sidebar__item--active::before {
  content: '';
  position: absolute;
  left: 0;
  top: 8px;
  bottom: 8px;
  width: 3px;
  border-radius: 0 2px 2px 0;
  background: var(--action-primary);
}

@media (max-width: 1023px) {
  .sidebar {
    position: fixed;
    inset: 0 auto 0 0;
    z-index: 50;
    width: min(320px, 85vw);
    box-shadow: var(--shadow-3);
    transform: translateX(-100%);
    visibility: hidden;
    transition:
      transform 200ms ease,
      visibility 0s linear 200ms;
  }
  .sidebar--open {
    transform: none;
    visibility: visible;
    transition: transform 200ms ease;
  }
  .sidebar__close {
    flex: none;
    display: inline-flex;
    align-items: center;
    justify-content: center;
    width: 44px;
    height: 44px;
    border: 0;
    border-radius: var(--radius-md);
    background: transparent;
    color: var(--text-secondary);
  }
  .sidebar__close:hover {
    background: var(--bg-page);
    color: var(--text-primary);
  }
}
</style>
