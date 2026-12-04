// Shared course & section types (actual courses are loaded dynamically per user from /api/courses).

export type SectionKind = 'practice'
export type SectionId = string

export interface CourseSection {
  id: SectionId
  label: string
  kind?: SectionKind
}

export interface CourseConfig {
  id: string
  code: string
  slug: string
  name: string
  sections: CourseSection[]
  active: boolean
  inBuiltin?: boolean
  sortOrder: number
}

export function findSection(
  course: CourseConfig | undefined,
  sectionId: string | undefined | null,
): CourseSection | undefined {
  if (!course || !sectionId) return undefined
  return course.sections.find((s) => s.id.toLowerCase() === sectionId.toLowerCase())
}
