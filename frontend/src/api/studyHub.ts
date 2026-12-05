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
  owner: boolean
  createdAt: string
}

export interface AuthResponse {
  token: string
  user: AuthUser
}

export interface AuthConfig {
  registrationOpen: boolean
}

export interface PresenceSummary {
  totalUsers: number
  activeUsers: number
  onlineUsers: number
}

export interface AdminUserCard {
  id: string
  username: string
  displayName: string
  owner: boolean
  active: boolean
  online: boolean
  lastSeenAt: string | null
  createdAt: string
}

export interface AdminUsersOverview {
  totalUsers: number
  onlineUsers: number
  activeUsers: number
  inactiveUsers: number
  users: AdminUserCard[]
}

export interface AdminUserCourseItem {
  id: string
  code: string
  name: string
  active: boolean
  sectionCount: number
  packageCount: number
}

export interface AdminUserAttemptItem {
  attemptId: string
  packageId: string
  packageTitle: string
  course: string
  section: string
  status: 'IN_PROGRESS' | 'SUBMITTED'
  scoreEarned: number | null
  scoreMax: number | null
  scorePercent: number | null
  elapsedSeconds: number
  updatedAt: string
  submittedAt: string | null
}

export interface AdminUserDetail {
  id: string
  username: string
  displayName: string
  owner: boolean
  active: boolean
  online: boolean
  lastSeenAt: string | null
  createdAt: string
  totalCourses: number
  totalPackages: number
  completedAttempts: number
  inProgressAttempts: number
  averageScorePercent: number | null
  courses: AdminUserCourseItem[]
  attempts: AdminUserAttemptItem[]
}

export interface BuiltinCourseCatalogItem {
  code: string
  slug: string
  name: string
  sections: CourseSectionPayload[]
  packageCount: number
  questionCount: number
  installed: boolean
  active: boolean
}

export interface InstallBuiltinsResult {
  coursesAdded: number
  coursesActivated: number
  packagesAdded: number
  courses: CourseConfig[]
}

export interface CourseSectionPayload {
  id: string
  label: string
}

export interface CreateCoursePayload {
  code: string
  name: string
  sections: CourseSectionPayload[]
  syncToBuiltin?: boolean
}

export interface UpdateCoursePayload {
  code?: string
  name?: string
  sections?: CourseSectionPayload[]
  active?: boolean
  syncToBuiltin?: boolean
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
  examType: string
  label: string
  date: string
  time?: string
  note?: string
}

export interface StudyPlanItem {
  id: string
  date: string
  startTime?: string
  endTime?: string
  course: string
  section: string
  packageId: string
  packageTitle: string
  note?: string
  done: boolean
  order?: number
  createdAt: string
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
  builtIn: boolean
  createdAt: string
}

export interface RestoreSummary {
  packages: number
  attempts: number
  preferences: number
  assets: number
}

export const studyHubApi = {
  authConfig: () => unwrap<AuthConfig>(api.get('/api/auth/config')),
  register: (payload: { username: string; displayName: string; password: string }) =>
    unwrap<AuthResponse>(api.post('/api/auth/register', payload)),
  login: (payload: { username: string; password: string }) =>
    unwrap<AuthResponse>(api.post('/api/auth/login', payload)),
  me: () => unwrap<AuthUser>(api.get('/api/auth/me')),
  ping: () => unwrap<PresenceSummary>(api.post('/api/auth/ping')),
  presence: () => unwrap<PresenceSummary>(api.get('/api/auth/presence')),
  logout: () => unwrap<void>(api.post('/api/auth/logout')),

  // Owner-only user management
  adminListUsers: () => unwrap<AdminUsersOverview>(api.get('/api/admin/users')),
  adminGetUserDetail: (userId: string) =>
    unwrap<AdminUserDetail>(api.get(`/api/admin/users/${encodeURIComponent(userId)}`)),
  adminSetUserActive: (userId: string, active: boolean) =>
    unwrap<AdminUserCard>(api.patch(`/api/admin/users/${encodeURIComponent(userId)}/active`, { active })),
  adminUpdateUserPassword: (userId: string, newPassword: string) =>
    unwrap<void>(api.put(`/api/admin/users/${encodeURIComponent(userId)}/password`, { newPassword })),
  adminExportUserBackup: (userId: string) =>
    unwrap<Record<string, unknown>>(api.get(`/api/admin/users/${encodeURIComponent(userId)}/export`)),
  adminDeleteUser: (userId: string) =>
    unwrap<void>(api.delete(`/api/admin/users/${encodeURIComponent(userId)}`)),

  listCourses: () => unwrap<CourseConfig[]>(api.get('/api/courses')),
  listBuiltinCourses: () => unwrap<BuiltinCourseCatalogItem[]>(api.get('/api/courses/builtins')),
  installBuiltins: (codes?: string[]) =>
    unwrap<InstallBuiltinsResult>(api.post('/api/courses/builtins/install', codes ? { codes } : {})),
  removeBuiltinCourse: (code: string) =>
    unwrap<void>(api.delete(`/api/courses/builtins/${encodeURIComponent(code)}`)),
  createCourse: (payload: CreateCoursePayload) =>
    unwrap<CourseConfig>(api.post('/api/courses', payload)),
  updateCourse: (id: string, payload: UpdateCoursePayload) =>
    unwrap<CourseConfig>(api.put(`/api/courses/${encodeURIComponent(id)}`, payload)),
  setCourseActive: (id: string, active: boolean) =>
    unwrap<CourseConfig>(api.patch(`/api/courses/${encodeURIComponent(id)}/active`, { active })),
  deleteCourse: (id: string) =>
    unwrap<void>(api.delete(`/api/courses/${encodeURIComponent(id)}`)),

  getDashboard: () => unwrap<DashboardData>(api.get('/api/dashboard')),

  listPackages: (course?: string, section?: string) =>
    unwrap<PackageSummary[]>(api.get('/api/packages', { params: { course, section } })),
  getPackage: (id: string) => unwrap<PackageDetail>(api.get(`/api/packages/${id}`)),
  importPackages: (packages: Package[], syncToBuiltin = false) =>
    unwrap<PackageDetail[]>(
      api.post('/api/packages/import', packages, { params: syncToBuiltin ? { syncToBuiltin: true } : undefined }),
    ),
  updatePackage: (id: string, payload: Package, syncToBuiltin = false) =>
    unwrap<PackageDetail>(
      api.put(`/api/packages/${id}`, payload, { params: syncToBuiltin ? { syncToBuiltin: true } : undefined }),
    ),
  deletePackage: (id: string, syncToBuiltin = false) =>
    unwrap<void>(
      api.delete(`/api/packages/${id}`, { params: syncToBuiltin ? { syncToBuiltin: true } : undefined }),
    ),

  listAssets: () => unwrap<MediaAssetItem[]>(api.get('/api/assets')),
  uploadAsset: (file: File, name?: string, asBuiltin = false) => {
    const form = new FormData()
    form.append('file', file)
    if (name?.trim()) form.append('name', name.trim())
    if (asBuiltin) form.append('asBuiltin', 'true')
    return unwrap<MediaAssetItem>(
      api.post('/api/assets', form, { headers: { 'Content-Type': 'multipart/form-data' } }),
    )
  },
  deleteAsset: (name: string, builtIn = false) =>
    unwrap<void>(
      api.delete(`/api/assets/${encodeURIComponent(name)}`, {
        params: builtIn ? { builtIn: true } : undefined,
      }),
    ),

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
