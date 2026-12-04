<script setup lang="ts">
import { computed } from 'vue'
import { RouterLink, useRoute, useRouter, type RouteLocationRaw } from 'vue-router'
import { FileUp, LogOut, Menu, User } from 'lucide-vue-next'
import { useBreadcrumb } from '@/composables/useBreadcrumb'
import { useAuthStore } from '@/stores/auth'

export interface Crumb {
  label: string
  to?: RouteLocationRaw
}

defineProps<{ drawerId: string; drawerOpen: boolean }>()
const emit = defineEmits<{ 'toggle-menu': [] }>()

const route = useRoute()
const router = useRouter()
const breadcrumb = useBreadcrumb()
const auth = useAuthStore()

// Pages may override crumbs with real data (course + package title); otherwise use route meta.
const crumbs = computed<Crumb[]>(() => {
  if (breadcrumb.override.value) return breadcrumb.override.value
  if (route.meta.title) return [{ label: route.meta.title }]
  return []
})

async function handleLogout() {
  await auth.logout()
  await router.replace({ name: 'login' })
}
</script>

<template>
  <header class="topbar">
    <button
      type="button"
      class="topbar__menu"
      :aria-expanded="drawerOpen"
      :aria-controls="drawerId"
      @click="emit('toggle-menu')"
    >
      <Menu :size="20" :stroke-width="1.75" aria-hidden="true" />
      <span>Menu</span>
    </button>
    <nav class="topbar__crumbs" aria-label="Breadcrumb">
      <ol>
        <li v-for="(crumb, index) in crumbs" :key="index">
          <RouterLink v-if="crumb.to && index < crumbs.length - 1" class="topbar__crumb-link" :to="crumb.to">
            {{ crumb.label }}
          </RouterLink>
          <span v-else :aria-current="index === crumbs.length - 1 ? 'page' : undefined">
            {{ crumb.label }}
          </span>
        </li>
      </ol>
    </nav>
    <div class="topbar__right">
      <RouterLink
        class="topbar__action"
        :to="{ name: 'import' }"
        aria-label="Import Soal"
        title="Import Soal"
      >
        <FileUp :size="18" :stroke-width="1.75" aria-hidden="true" />
        <span>Import</span>
      </RouterLink>
      <span v-if="auth.user" class="topbar__user" :title="auth.user.displayName">
        <User :size="16" :stroke-width="1.75" aria-hidden="true" />
        <span>@{{ auth.user.username }}</span>
      </span>
      <button
        v-if="auth.user"
        type="button"
        class="topbar__logout"
        aria-label="Keluar"
        title="Keluar"
        @click="handleLogout"
      >
        <LogOut :size="18" :stroke-width="1.75" aria-hidden="true" />
        <span>Keluar</span>
      </button>
    </div>
  </header>
</template>

<style scoped>
.topbar {
  position: sticky;
  top: 0;
  z-index: 20;
  display: flex;
  align-items: center;
  gap: var(--space-4);
  height: var(--topbar-height);
  padding: 0 var(--space-6);
  background: var(--bg-surface);
  border-bottom: 1px solid var(--border-default);
}
.topbar__menu {
  display: none;
}
.topbar__crumbs {
  flex: 1 1 auto;
  min-width: 0;
}
.topbar__crumbs ol {
  display: flex;
  align-items: center;
  margin: 0;
  padding: 0;
  list-style: none;
  font-size: 14px;
  line-height: 20px;
  color: var(--text-secondary);
  white-space: nowrap;
  overflow: hidden;
}
.topbar__crumbs li {
  overflow: hidden;
  text-overflow: ellipsis;
}
.topbar__crumbs li + li::before {
  content: '/';
  padding: 0 var(--space-2);
}
.topbar__crumbs [aria-current='page'] {
  color: var(--text-primary);
}
.topbar__crumb-link {
  color: inherit;
  text-decoration: none;
}
.topbar__crumb-link:hover {
  color: var(--text-primary);
  text-decoration: underline;
}
.topbar__right {
  display: flex;
  align-items: center;
  gap: var(--space-2);
  flex: none;
}
.topbar__user {
  display: inline-flex;
  align-items: center;
  gap: 6px;
  min-height: 40px;
  padding: 0 var(--space-3);
  border-radius: var(--radius-md);
  background: var(--bg-page);
  font-size: 13px;
  font-weight: 600;
  color: var(--text-secondary);
}
.topbar__action,
.topbar__logout,
.topbar__menu {
  flex: none;
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
  min-height: 40px;
  padding: 0 var(--space-3);
  border: 1px solid var(--border-default);
  border-radius: var(--radius-md);
  background: var(--bg-surface);
  font-size: 13px;
  line-height: 20px;
  font-weight: 600;
  color: var(--text-primary);
  text-decoration: none;
  cursor: pointer;
}
.topbar__menu {
  display: none;
}
.topbar__action:hover,
.topbar__menu:hover {
  background: var(--bg-page);
  border-color: var(--border-strong);
  color: var(--text-primary);
}
.topbar__logout:hover {
  border-color: var(--error);
  background: var(--error-subtle);
  color: var(--error);
}

@media (max-width: 1023px) {
  .topbar {
    padding: 0 var(--space-4);
    gap: var(--space-3);
  }
  .topbar__menu {
    display: inline-flex;
  }
}
@media (max-width: 640px) {
  .topbar__crumbs {
    font-size: 13px;
  }
  .topbar__user {
    display: none;
  }
  .topbar__action span,
  .topbar__logout span {
    display: none;
  }
  .topbar__action,
  .topbar__logout {
    width: 40px;
    justify-content: center;
    padding: 0;
  }
}
</style>
