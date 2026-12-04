import { api, unwrap } from './client'
import type { CourseConfig } from '@/config/courses.config'
import type { Package, PackageDetail, PackageSummary } from '@/schemas/package.schema'
import type {
  AnswerValue,
  Attempt,
  AttemptConfig,
  ScoreBreakdown,
  SelfGradeValue,
} from '@/schemas/attempt.schema'

export interface AuthUser {
  id: string
  username: string
  displayName: string
  createdAt: string
}

export interface AuthResponse {
  token: string
  user: AuthUser
}

export interface CourseSectionPayload {
  id: string
  label: string
}

export interface CreateCoursePayload {
  code: string
  name: string
  sections: CourseSectionPayload[]
}

export interface UpdateCoursePayload {
  code?: string
  name?: string
  sections?: CourseSectionPayload[]
  active?: boolean
}

export interface CreateAttemptPayload {
  packageId: string
  sourceAttemptId?: string | null
  questionOrder: string[]
  optionOrders: Record<string, string[]>
  config: AttemptConfig
  timerMinutes: number | null
}

export interface SaveAttemptPayload {
  expectedRevision: number
  forceOverwrite?: boolean
  currentIndex?: number
  answers?: Record<string, AnswerValue>
  flags?: string[]
  scratchpad?: Record<string, string>
  endsAt?: string | null
  pausedAt?: string | null
  totalPausedMs?: number
  elapsedSeconds?: number
}

export interface SubmitAttemptPayload {
  answers: Record<string, AnswerValue>
  flags: string[]
  scratchpad: Record<string, string>
  elapsedSeconds: number
  scoreEarned: number
  scoreMax: number
  scoreBreakdown: ScoreBreakdown
}

export interface SelfGradePayload {
  selfGrades: Record<string, SelfGradeValue>
  scoreEarned: number
  scoreMax: number
  scoreBreakdown: ScoreBreakdown
}

export interface DashboardSummary {
  totalPackages: number
  totalQuestions: number
  completedAttempts: number
  inProgressAttempts: number
  averageScorePercent: number | null
}

export interface DashboardContinueItem {
  attemptId: string
  packageId: string
  course: string
  section: string
  packageTitle: string
  answeredCount: number
  totalQuestions: number
  currentIndex: number
  startedAt: string
  updatedAt: string
  endsAt: string | null
}

export interface DashboardRecentAttempt {
  attemptId: string
  packageId: string
  course: string
  section: string
  packageTitle: string
  scoreEarned: number
  scoreMax: number
  scorePercent: number
  elapsedSeconds: number
  submittedAt: string
  pendingSelfGradeCount: number
  retryWrong: boolean
}

export interface DashboardRecentScore {
  packageId: string
  course: string
  section: string
  packageTitle: string
  attemptCount: number
  lastScorePercent: number
  bestScorePercent: number
  lastAttemptId: string
  lastSubmittedAt: string
}

export interface DashboardWeakTopic {
  course: string
  topic: string
  earned: number
  max: number
  accuracyPercent: number
  questionCount: number
  recommendedPackageId: string | null
  recommendedSection: string | null
  recommendedPackageTitle: string | null
}

export interface ExamDateItem {
  id: string
  course: string
  section: string
  label: string
  date: string
}

export interface DashboardData {
  summary: DashboardSummary
  continueItem: DashboardContinueItem | null
  recentAttempts: DashboardRecentAttempt[]
  recentScores: DashboardRecentScore[]
  weakTopics: DashboardWeakTopic[]
  examDates: ExamDateItem[]
}

export interface MediaAssetItem {
  id: string
  name: string
  mimeType: string
  sizeBytes: number
  reference: string
  url: string
  createdAt: string
}

export interface RestoreSummary {
  packages: number
  attempts: number
  preferences: number
  assets: number
}

export const studyHubApi = {
  register: (payload: { username: string; displayName: string; password: string }) =>
    unwrap<AuthResponse>(api.post('/api/auth/register', payload)),
  login: (payload: { username: string; password: string }) =>
    unwrap<AuthResponse>(api.post('/api/auth/login', payload)),
  me: () => unwrap<AuthUser>(api.get('/api/auth/me')),
  logout: () => unwrap<void>(api.post('/api/auth/logout')),

  listCourses: () => unwrap<CourseConfig[]>(api.get('/api/courses')),
  createCourse: (payload: CreateCoursePayload) =>
    unwrap<CourseConfig>(api.post('/api/courses', payload)),
  updateCourse: (id: string, payload: UpdateCoursePayload) =>
    unwrap<CourseConfig>(api.put(`/api/courses/${encodeURIComponent(id)}`, payload)),
  setCourseActive: (id: string, active: boolean) =>
    unwrap<CourseConfig>(api.patch(`/api/courses/${encodeURIComponent(id)}/active`, { active })),

  getDashboard: () => unwrap<DashboardData>(api.get('/api/dashboard')),

  listPackages: (course?: string, section?: string) =>
    unwrap<PackageSummary[]>(api.get('/api/packages', { params: { course, section } })),
  getPackage: (id: string) => unwrap<PackageDetail>(api.get(`/api/packages/${id}`)),
  importPackages: (packages: Package[]) =>
    unwrap<PackageDetail[]>(api.post('/api/packages/import', packages)),
  updatePackage: (id: string, payload: Package) =>
    unwrap<PackageDetail>(api.put(`/api/packages/${id}`, payload)),
  deletePackage: (id: string) => unwrap<void>(api.delete(`/api/packages/${id}`)),

  listAssets: () => unwrap<MediaAssetItem[]>(api.get('/api/assets')),
  uploadAsset: (file: File, name?: string) => {
    const form = new FormData()
    form.append('file', file)
    if (name?.trim()) form.append('name', name.trim())
    return unwrap<MediaAssetItem>(
      api.post('/api/assets', form, { headers: { 'Content-Type': 'multipart/form-data' } }),
    )
  },
  deleteAsset: (name: string) =>
    unwrap<void>(api.delete(`/api/assets/${encodeURIComponent(name)}`)),

  listAttempts: (packageId?: string) =>
    unwrap<Attempt[]>(api.get('/api/attempts', { params: { packageId } })),
  getAttempt: (id: string) => unwrap<Attempt>(api.get(`/api/attempts/${id}`)),
  createAttempt: (payload: CreateAttemptPayload) =>
    unwrap<Attempt>(api.post('/api/attempts', payload)),
  autosaveAttempt: (id: string, payload: SaveAttemptPayload) =>
    unwrap<Attempt>(api.patch(`/api/attempts/${id}`, payload)),
  submitAttempt: (id: string, payload: SubmitAttemptPayload) =>
    unwrap<Attempt>(api.post(`/api/attempts/${id}/submit`, payload)),
  updateSelfGrade: (id: string, payload: SelfGradePayload) =>
    unwrap<Attempt>(api.patch(`/api/attempts/${id}/self-grade`, payload)),
  deleteAttempt: (id: string) => unwrap<void>(api.delete(`/api/attempts/${id}`)),

  listPreferences: () => unwrap<Record<string, unknown>>(api.get('/api/preferences')),
  putPreference: (key: string, value: unknown) =>
    unwrap<unknown>(api.put(`/api/preferences/${encodeURIComponent(key)}`, value)),
  exportBackup: () => unwrap<Record<string, unknown>>(api.get('/api/backup')),
  restoreBackup: (payload: Record<string, unknown>) =>
    unwrap<RestoreSummary>(api.post('/api/backup/restore', payload)),
  resetSeed: () => unwrap<void>(api.post('/api/settings/reset-seed')),
}
