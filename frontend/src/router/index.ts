import { createRouter, createWebHistory } from 'vue-router'
import { setUnauthorizedHandler } from '@/api/client'
import { useBreadcrumb } from '@/composables/useBreadcrumb'
import { useAuthStore } from '@/stores/auth'
import { useCoursesStore } from '@/stores/courses'

declare module 'vue-router' {
  interface RouteMeta {
    title?: string
    navKey?: string
    bareLayout?: boolean
    public?: boolean
    ownerOnly?: boolean
  }
}

const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  scrollBehavior: () => ({ top: 0 }),
  routes: [
    {
      path: '/login',
      name: 'login',
      component: () => import('@/views/AuthView.vue'),
      meta: { title: 'Sign In', bareLayout: true, public: true },
    },
    {
      path: '/register',
      name: 'register',
      component: () => import('@/views/AuthView.vue'),
      meta: { title: 'Create Account', bareLayout: true, public: true },
    },
    {
      path: '/',
      name: 'dashboard',
      component: () => import('@/views/DashboardView.vue'),
      meta: { title: 'Dashboard' },
    },
    {
      path: '/study-plan',
      name: 'study-plan',
      component: () => import('@/views/StudyPlanView.vue'),
      meta: { title: 'Study Plan' },
    },
    {
      path: '/c/:course/:section',
      name: 'section',
      component: () => import('@/views/SectionListView.vue'),
    },
    {
      path: '/c/:course/:section/:packageId',
      name: 'section-detail',
      component: () => import('@/views/SectionDetailView.vue'),
    },
    {
      path: '/take/:attemptId',
      name: 'take',
      component: () => import('@/views/QuizTakeView.vue'),
      meta: { title: 'Practice Session', bareLayout: true },
    },
    {
      path: '/result/:attemptId',
      name: 'result',
      component: () => import('@/views/QuizResultView.vue'),
      meta: { title: 'Results & Review' },
    },
    {
      path: '/print/package/:packageId',
      name: 'print-package',
      component: () => import('@/views/PrintPracticeView.vue'),
      meta: { title: 'PDF Print Preview', bareLayout: true },
    },
    {
      path: '/print/attempt/:attemptId',
      name: 'print-attempt',
      component: () => import('@/views/PrintPracticeView.vue'),
      meta: { title: 'PDF Result Preview', bareLayout: true },
    },
    {
      path: '/print/study-plan',
      name: 'print-study-plan',
      component: () => import('@/views/PrintStudyPlanView.vue'),
      meta: { title: 'Print Study Plan Checklist', bareLayout: true },
    },
    {
      path: '/import',
      name: 'import',
      component: () => import('@/views/ImportView.vue'),
      meta: { title: 'Import' },
    },
    {
      path: '/admin/users',
      name: 'admin-users',
      component: () => import('@/views/AdminUsersView.vue'),
      meta: { title: 'Users', ownerOnly: true, navKey: 'admin-users' },
    },
    {
      path: '/admin/users/:userId',
      name: 'admin-user-detail',
      component: () => import('@/views/AdminUserDetailView.vue'),
      meta: { title: 'User Details', ownerOnly: true, navKey: 'admin-users' },
    },
    {
      path: '/settings',
      name: 'settings',
      component: () => import('@/views/SettingsView.vue'),
      meta: { title: 'Settings' },
    },
    {
      path: '/:pathMatch(.*)*',
      name: 'not-found',
      component: () => import('@/views/NotFoundView.vue'),
      meta: { title: 'Page Not Found' },
    },
  ],
})

setUnauthorizedHandler(() => {
  const auth = useAuthStore()
  auth.clearSession()
  const cur = router.currentRoute.value
  if (!cur.meta.public) {
    void router.replace({ name: 'login', query: { redirect: cur.fullPath } })
  }
})

router.beforeEach(async (to) => {
  const auth = useAuthStore()
  if (!auth.initialized) {
    await auth.bootstrap()
  }

  if (to.meta.public) {
    if (auth.isAuthenticated) {
      return { name: 'dashboard' }
    }
    return true
  }

  if (!auth.isAuthenticated) {
    return { name: 'login', query: to.fullPath !== '/' ? { redirect: to.fullPath } : undefined }
  }

  if (to.meta.ownerOnly && !auth.user?.owner) {
    return { name: 'dashboard' }
  }

  const coursesStore = useCoursesStore()
  if (!coursesStore.loaded) {
    try {
      await coursesStore.load()
    } catch {
      // ignore if request fails; view shows error
    }
  }
  return true
})

router.afterEach((to, from) => {
  if (to.path !== from.path) useBreadcrumb().reset()
  document.title = to.meta.title ? `${to.meta.title} · Study Hub` : 'Study Hub'
})

export default router
