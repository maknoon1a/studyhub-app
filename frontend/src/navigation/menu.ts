import type { Component } from 'vue'
import type { RouteLocationRaw } from 'vue-router'
import {
  BookOpen,
  ClipboardCheck,
  FileSpreadsheet,
  FileUp,
  GraduationCap,
  House,
  ListChecks,
  Settings,
} from 'lucide-vue-next'
import type { CourseConfig, CourseSection } from '@/config/courses.config'

export interface NavItem {
  key: string
  label: string
  icon: Component
  to: RouteLocationRaw
}

export interface NavGroup {
  key: string
  label: string
  caption?: string
  items: NavItem[]
}

function sectionIcon(section: CourseSection): Component {
  const id = section.id.toLowerCase()
  if (id.includes('uas')) return GraduationCap
  if (id.includes('kuis')) return ListChecks
  if (id.includes('worksheet')) return FileSpreadsheet
  if (id.includes('slide')) return BookOpen
  if (id.includes('scele')) return ClipboardCheck
  return ClipboardCheck
}

export function buildNavigation(courses: CourseConfig[]): {
  top: NavItem[]
  courses: NavGroup[]
  bottom: NavItem[]
} {
  return {
    top: [{ key: 'dashboard', label: 'Dashboard', icon: House, to: { name: 'dashboard' } }],
    courses: courses
      .filter((c) => c.active)
      .map((course) => ({
        key: course.slug,
        label: course.code,
        caption: course.name,
        items: course.sections.map((section) => ({
          key: `${course.slug}/${section.id}`,
          label: section.label,
          icon: sectionIcon(section),
          to: { name: 'section', params: { course: course.slug, section: section.id } },
        })),
      })),
    bottom: [
      { key: 'import', label: 'Import Soal', icon: FileUp, to: { name: 'import' } },
      { key: 'settings', label: 'Pengaturan', icon: Settings, to: { name: 'settings' } },
    ],
  }
}
