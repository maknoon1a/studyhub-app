import type { Component } from 'vue'
import type { RouteLocationRaw } from 'vue-router'
import {
  BarChart3,
  BookOpen,
  BookOpenText,
  CalendarCheck2,
  ClipboardCheck,
  Clock,
  FileCheck2,
  FileSpreadsheet,
  FileUp,
  GraduationCap,
  House,
  Languages,
  ListChecks,
  PenTool,
  Settings,
  Sparkles,
  Trophy,
  Users,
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
  if (id === 'performance') return BarChart3
  if (id.includes('tryout')) return Trophy
  if (id.includes('grammar')) return Languages
  if (id.includes('tenses')) return Clock
  if (id.includes('structure')) return FileCheck2
  if (id.includes('reading')) return BookOpenText
  if (id.includes('vocab')) return Sparkles
  if (id.includes('writing')) return PenTool
  if (id.includes('uas')) return GraduationCap
  if (id.includes('kuis')) return ListChecks
  if (id.includes('worksheet')) return FileSpreadsheet
  if (id.includes('slide')) return BookOpen
  if (id.includes('scele')) return ClipboardCheck
  return ClipboardCheck
}

export function buildNavigation(
  courses: CourseConfig[],
  isOwner = false,
): {
  top: NavItem[]
  courses: NavGroup[]
  bottom: NavItem[]
} {
  const bottom: NavItem[] = [
    { key: 'import', label: 'Import', icon: FileUp, to: { name: 'import' } },
  ]
  if (isOwner) {
    bottom.push({
      key: 'admin-users',
      label: 'Users',
      icon: Users,
      to: { name: 'admin-users' },
    })
  }
  bottom.push({ key: 'settings', label: 'Settings', icon: Settings, to: { name: 'settings' } })

  return {
    top: [
      { key: 'dashboard', label: 'Dashboard', icon: House, to: { name: 'dashboard' } },
      { key: 'study-plan', label: 'Study Plan', icon: CalendarCheck2, to: { name: 'study-plan' } },
    ],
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
    bottom,
  }
}
