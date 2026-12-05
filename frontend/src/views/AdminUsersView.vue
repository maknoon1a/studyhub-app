<script setup lang="ts">
import { onMounted, ref } from 'vue'
import { ChevronRight, RefreshCw, Shield, Users } from 'lucide-vue-next'
import { studyHubApi, type AdminUsersOverview } from '@/api/studyHub'
import { parseApiError } from '@/utils/apiError'
import { tanggalJam } from '@/utils/format'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import StatCard from '@/components/ui/StatCard.vue'

const loading = ref(true)
const error = ref('')
const overview = ref<AdminUsersOverview | null>(null)

async function load() {
  loading.value = true
  error.value = ''
  try {
    overview.value = await studyHubApi.adminListUsers()
  } catch (e) {
    error.value = parseApiError(e, 'Failed to load user list.').message
  } finally {
    loading.value = false
  }
}

onMounted(load)
</script>

<template>
  <PageHeader title="Users" subtitle="Live online presence, account status, and per-user study activity.">
    <template #actions>
      <AppButton variant="secondary" :icon="RefreshCw" :loading="loading" @click="load">
        Refresh
      </AppButton>
    </template>
  </PageHeader>

  <LoadingState v-if="loading && !overview" label="Loading users…" />
  <AppAlert v-else-if="error" tone="error" title="Could not load users">
    <p>{{ error }}</p>
    <AppButton class="retry" variant="secondary" size="sm" @click="load">Try again</AppButton>
  </AppAlert>

  <template v-else-if="overview">
    <section class="stats-grid" aria-label="User summary">
      <StatCard label="Total Users" :value="String(overview.totalUsers)" caption="registered accounts" />
      <StatCard label="Online Now" :value="String(overview.onlineUsers)" caption="active in last 3 min" />
      <StatCard label="Active Accounts" :value="String(overview.activeUsers)" caption="can sign in" />
      <StatCard label="Disabled" :value="String(overview.inactiveUsers)" caption="data preserved" />
    </section>

    <section class="user-grid" aria-label="User list">
      <RouterLink
        v-for="u in overview.users"
        :key="u.id"
        class="panel user-card"
        :class="{ 'user-card--inactive': !u.active }"
        :to="{ name: 'admin-user-detail', params: { userId: u.id } }"
      >
        <div class="user-card__head">
          <div class="user-card__identity">
            <span class="status-dot" :class="u.online ? 'status-dot--online' : 'status-dot--offline'" aria-hidden="true" />
            <div class="user-card__names">
              <strong class="user-card__display">{{ u.displayName }}</strong>
              <span class="t-caption t-secondary">@{{ u.username }}</span>
            </div>
          </div>
          <div class="user-card__badges">
            <AppBadge v-if="u.owner" tone="info" label="Owner" />
            <AppBadge v-if="!u.active" tone="error" label="Disabled" />
          </div>
        </div>

        <div class="user-card__foot">
          <span v-if="u.online" class="presence-text presence-text--online">
            Online now
          </span>
          <span v-else class="presence-text">
            Offline ·
            {{ u.lastSeenAt ? `last seen ${tanggalJam(u.lastSeenAt)}` : 'never signed in' }}
          </span>
          <ChevronRight :size="16" :stroke-width="1.75" class="user-card__arrow" aria-hidden="true" />
        </div>
      </RouterLink>
    </section>

    <p v-if="overview.users.length === 0" class="t-body-sm t-secondary empty-note">
      <Users :size="16" aria-hidden="true" /> No registered users yet.
    </p>
    <p class="t-caption t-secondary owner-hint">
      <Shield :size="13" aria-hidden="true" /> Open any user card to disable or delete an account, export their JSON backup, reset their password, or inspect practice activity.
    </p>
  </template>
</template>

<style scoped>
.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-4);
}
.user-grid {
  display: grid;
  grid-template-columns: repeat(3, minmax(0, 1fr));
  gap: var(--space-4);
}
.user-card {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: var(--space-4);
  padding: var(--space-4) var(--space-5);
  text-decoration: none;
  color: inherit;
  transition: border-color var(--duration-fast), box-shadow var(--duration-fast);
}
.user-card:hover {
  border-color: var(--action-primary);
  box-shadow: var(--shadow-2);
}
.user-card--inactive {
  opacity: 0.76;
  background: var(--bg-page);
}
.user-card__head {
  display: flex;
  align-items: flex-start;
  justify-content: space-between;
  gap: var(--space-2);
}
.user-card__identity {
  display: flex;
  align-items: center;
  gap: var(--space-3);
  min-width: 0;
}
.user-card__names {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.user-card__display {
  font-size: 15px;
  line-height: 20px;
  font-weight: 700;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.user-card__badges {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: none;
}
.status-dot {
  width: 10px;
  height: 10px;
  border-radius: 999px;
  flex: none;
}
.status-dot--online {
  background: #16a34a;
  box-shadow: 0 0 0 3px rgba(22, 163, 74, 0.2);
}
.status-dot--offline {
  background: var(--text-tertiary);
  opacity: 0.55;
}
.user-card__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  padding-top: var(--space-3);
  border-top: 1px solid var(--divider);
}
.presence-text {
  font-size: 12px;
  line-height: 16px;
  color: var(--text-secondary);
}
.presence-text--online {
  color: #15803d;
  font-weight: 600;
}
.user-card__arrow {
  color: var(--text-tertiary);
  flex: none;
}
.owner-hint {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.empty-note {
  display: inline-flex;
  align-items: center;
  gap: 6px;
}
.retry {
  margin-top: var(--space-3);
}
@media (max-width: 1023px) {
  .stats-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
  .user-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
@media (max-width: 640px) {
  .user-grid {
    grid-template-columns: 1fr;
  }
}
</style>
