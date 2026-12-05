<script setup lang="ts">
import { computed, onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  ArrowLeft,
  BookOpen,
  Download,
  History,
  KeyRound,
  Trash2,
  UserCheck,
  UserX,
} from 'lucide-vue-next'
import { studyHubApi, type AdminUserDetail } from '@/api/studyHub'
import { useBreadcrumb } from '@/composables/useBreadcrumb'
import { useToast } from '@/composables/useToast'
import { parseApiError } from '@/utils/apiError'
import { angka, durasi, persen, tanggalJam } from '@/utils/format'
import AppAlert from '@/components/ui/AppAlert.vue'
import AppBadge from '@/components/ui/AppBadge.vue'
import AppButton from '@/components/ui/AppButton.vue'
import AppModal from '@/components/ui/AppModal.vue'
import LoadingState from '@/components/ui/LoadingState.vue'
import PageHeader from '@/components/ui/PageHeader.vue'
import StatCard from '@/components/ui/StatCard.vue'
import TextField from '@/components/ui/TextField.vue'

const route = useRoute()
const router = useRouter()
const breadcrumb = useBreadcrumb()
const toast = useToast()

const userId = computed(() => String(route.params.userId))
const loading = ref(true)
const error = ref('')
const detail = ref<AdminUserDetail | null>(null)

const togglingActive = ref(false)
const exporting = ref(false)

const pwModalOpen = ref(false)
const newPassword = ref('')
const confirmPassword = ref('')
const pwError = ref('')
const savingPw = ref(false)

const deleteModalOpen = ref(false)
const deleteConfirmText = ref('')
const deletingUser = ref(false)

const canConfirmDelete = computed(() => {
  if (!detail.value) return false
  return deleteConfirmText.value.trim().toLowerCase() === detail.value.username.toLowerCase()
})

async function load() {
  loading.value = true
  error.value = ''
  try {
    const data = await studyHubApi.adminGetUserDetail(userId.value)
    detail.value = data
    document.title = `@${data.username} · Users · Study Hub`
    breadcrumb.set([
      { label: 'Users', to: { name: 'admin-users' } },
      { label: `@${data.username}` },
    ])
  } catch (e) {
    error.value = parseApiError(e, 'Failed to load user details.').message
  } finally {
    loading.value = false
  }
}

onMounted(load)
watch(userId, load)

async function toggleActive() {
  if (!detail.value || togglingActive.value) return
  togglingActive.value = true
  try {
    const nextActive = !detail.value.active
    await studyHubApi.adminSetUserActive(detail.value.id, nextActive)
    toast.success(
      nextActive
        ? `Account @${detail.value.username} reactivated.`
        : `Account @${detail.value.username} disabled. All data was preserved.`,
    )
    await load()
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to update account status.').message)
  } finally {
    togglingActive.value = false
  }
}

async function exportUserJson() {
  if (!detail.value || exporting.value) return
  exporting.value = true
  try {
    const envelope = await studyHubApi.adminExportUserBackup(detail.value.id)
    const json = JSON.stringify(envelope, null, 2)
    const blob = new Blob([json], { type: 'application/json;charset=utf-8' })
    const url = URL.createObjectURL(blob)
    const a = document.createElement('a')
    a.href = url
    a.download = `studyhub-backup-${detail.value.username}-${new Date().toISOString().slice(0, 10)}.json`
    a.click()
    URL.revokeObjectURL(url)
    toast.success(`Downloaded JSON backup for @${detail.value.username}.`)
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to export user backup.').message)
  } finally {
    exporting.value = false
  }
}

function openPasswordModal() {
  newPassword.value = ''
  confirmPassword.value = ''
  pwError.value = ''
  pwModalOpen.value = true
}

async function submitPassword() {
  if (!detail.value) return
  pwError.value = ''
  if (newPassword.value.length < 6) {
    pwError.value = 'New password must be at least 6 characters.'
    return
  }
  if (newPassword.value !== confirmPassword.value) {
    pwError.value = 'Password confirmation does not match.'
    return
  }
  savingPw.value = true
  try {
    await studyHubApi.adminUpdateUserPassword(detail.value.id, newPassword.value)
    pwModalOpen.value = false
    toast.success(`Password updated for @${detail.value.username}.`)
  } catch (e) {
    pwError.value = parseApiError(e, 'Failed to update password.').message
  } finally {
    savingPw.value = false
  }
}

function openDeleteModal() {
  if (!detail.value || detail.value.owner) return
  deleteConfirmText.value = ''
  deleteModalOpen.value = true
}

async function confirmDeleteUser() {
  if (!detail.value || detail.value.owner || !canConfirmDelete.value || deletingUser.value) return
  deletingUser.value = true
  try {
    const username = detail.value.username
    await studyHubApi.adminDeleteUser(detail.value.id)
    deleteModalOpen.value = false
    toast.success(`Account @${username} permanently deleted.`)
    await router.replace({ name: 'admin-users' })
  } catch (e) {
    toast.error(parseApiError(e, 'Failed to delete user account.').message)
  } finally {
    deletingUser.value = false
  }
}
</script>

<template>
  <PageHeader
    :title="detail ? detail.displayName : 'User Details'"
    :subtitle="detail ? `@${detail.username} · joined ${tanggalJam(detail.createdAt)}` : undefined"
  >
    <template #actions>
      <AppButton variant="secondary" :icon="ArrowLeft" :to="{ name: 'admin-users' }">
        Back
      </AppButton>
    </template>
  </PageHeader>

  <LoadingState v-if="loading" label="Loading user details…" />
  <AppAlert v-else-if="error" tone="error" title="Could not load user details">
    <p>{{ error }}</p>
    <AppButton class="retry" variant="secondary" size="sm" @click="load">Try again</AppButton>
  </AppAlert>

  <template v-else-if="detail">
    <!-- Status & Account Actions -->
    <section class="panel account-card">
      <div class="account-card__status">
        <div class="account-card__badges">
          <AppBadge v-if="detail.owner" tone="info" label="Owner" />
          <AppBadge :tone="detail.active ? 'success' : 'error'" :label="detail.active ? 'Active' : 'Disabled'" />
          <AppBadge
            :tone="detail.online ? 'success' : 'neutral'"
            :label="
              detail.online
                ? 'Online now'
                : detail.lastSeenAt
                  ? `Offline · last seen ${tanggalJam(detail.lastSeenAt)}`
                  : 'Offline · never signed in'
            "
          />
        </div>
        <p class="t-caption t-secondary">
          Disabling an account only blocks sign-in — all data stays intact and can be exported as JSON and imported into another account via Settings → Restore JSON.
        </p>
      </div>

      <div class="account-card__actions">
        <AppButton
          size="sm"
          variant="secondary"
          :icon="Download"
          :loading="exporting"
          loading-text="Exporting…"
          @click="exportUserJson"
        >
          Export JSON
        </AppButton>
        <AppButton size="sm" variant="secondary" :icon="KeyRound" @click="openPasswordModal">
          Change Password
        </AppButton>
        <AppButton
          v-if="!detail.owner"
          size="sm"
          :variant="detail.active ? 'secondary' : 'primary'"
          :icon="detail.active ? UserX : UserCheck"
          :loading="togglingActive"
          @click="toggleActive"
        >
          {{ detail.active ? 'Deactivate Account' : 'Reactivate Account' }}
        </AppButton>
        <AppButton
          v-if="!detail.owner"
          size="sm"
          variant="destructive"
          :icon="Trash2"
          @click="openDeleteModal"
        >
          Delete Account
        </AppButton>
      </div>
    </section>

    <!-- Activity Stats -->
    <section class="stats-grid" aria-label="Activity summary">
      <StatCard label="Courses" :value="String(detail.totalCourses)" :caption="`${detail.totalPackages} packages`" />
      <StatCard label="Completed Attempts" :value="String(detail.completedAttempts)" caption="submitted sets" />
      <StatCard label="In Progress" :value="String(detail.inProgressAttempts)" caption="active sessions" />
      <StatCard
        label="Average Score"
        :value="persen(detail.averageScorePercent)"
        :caption="detail.completedAttempts > 0 ? 'across completed sets' : '—'"
      />
    </section>

    <!-- Courses -->
    <section class="panel block">
      <h2 class="t-h4 block__title">
        <BookOpen :size="18" :stroke-width="1.75" aria-hidden="true" />
        Enrolled Courses ({{ detail.courses.length }})
      </h2>
      <p v-if="detail.courses.length === 0" class="t-body-sm t-secondary">
        This user has not added any courses yet.
      </p>
      <ul v-else class="list">
        <li v-for="c in detail.courses" :key="c.id" class="list-row">
          <div class="list-row__main">
            <div class="list-row__top">
              <strong>{{ c.code }}</strong>
              <AppBadge :tone="c.active ? 'success' : 'neutral'" :label="c.active ? 'Active' : 'Hidden'" />
            </div>
            <span class="t-body-sm t-secondary">{{ c.name }}</span>
          </div>
          <span class="t-caption t-secondary">
            {{ c.sectionCount }} sections · {{ c.packageCount }} packages
          </span>
        </li>
      </ul>
    </section>

    <!-- Attempts / Quiz Activity -->
    <section class="panel block">
      <h2 class="t-h4 block__title">
        <History :size="18" :stroke-width="1.75" aria-hidden="true" />
        Practice Activity ({{ detail.attempts.length }})
      </h2>
      <p v-if="detail.attempts.length === 0" class="t-body-sm t-secondary">
        No practice attempts yet.
      </p>
      <ul v-else class="list">
        <li v-for="a in detail.attempts" :key="a.attemptId" class="list-row">
          <div class="list-row__main">
            <div class="list-row__top">
              <AppBadge tone="outline" :label="`${a.course} · ${a.section}`" />
              <AppBadge
                :tone="a.status === 'SUBMITTED' ? 'success' : 'warning'"
                :label="a.status === 'SUBMITTED' ? 'Completed' : 'In Progress'"
              />
              <strong>{{ a.packageTitle }}</strong>
            </div>
            <span class="t-caption t-secondary">
              Duration {{ durasi(a.elapsedSeconds) }} ·
              {{ a.submittedAt ? `submitted ${tanggalJam(a.submittedAt)}` : `updated ${tanggalJam(a.updatedAt)}` }}
            </span>
          </div>
          <div class="attempt-score">
            <template v-if="a.status === 'SUBMITTED' && a.scorePercent !== null">
              <strong>{{ persen(a.scorePercent) }}</strong>
              <span class="t-caption t-secondary">
                {{ angka(a.scoreEarned ?? 0) }}/{{ angka(a.scoreMax ?? 0) }}
              </span>
            </template>
            <span v-else class="t-caption t-secondary">In progress</span>
          </div>
        </li>
      </ul>
    </section>

    <!-- Edit Password Modal -->
    <AppModal
      v-model:open="pwModalOpen"
      :title="`Change Password for @${detail.username}`"
      description="The new password takes effect immediately on their next sign-in."
      :busy="savingPw"
    >
      <div class="pw-form">
        <AppAlert v-if="pwError" tone="error" title="Check password">
          {{ pwError }}
        </AppAlert>
        <TextField
          v-model="newPassword"
          label="New password"
          type="password"
          placeholder="Minimum 6 characters"
          autocomplete="new-password"
          required
        />
        <TextField
          v-model="confirmPassword"
          label="Confirm new password"
          type="password"
          placeholder="Re-enter new password"
          autocomplete="new-password"
          required
        />
      </div>
      <template #footer>
        <AppButton variant="secondary" :disabled="savingPw" @click="pwModalOpen = false">
          Cancel
        </AppButton>
        <AppButton :loading="savingPw" loading-text="Saving…" @click="submitPassword">
          Save Password
        </AppButton>
      </template>
    </AppModal>

    <!-- Delete Account Confirmation Modal -->
    <AppModal
      v-model:open="deleteModalOpen"
      :title="`Delete @${detail.username} permanently?`"
      description="This action cannot be undone. Consider exporting their JSON backup first."
      :busy="deletingUser"
    >
      <div class="pw-form">
        <AppAlert tone="error" title="Permanent data removal">
          <p>
            Deleting <strong>@{{ detail.username }}</strong> will permanently erase
            <strong>{{ detail.totalCourses }}</strong> courses,
            <strong>{{ detail.totalPackages }}</strong> packages,
            <strong>{{ detail.completedAttempts + detail.inProgressAttempts }}</strong> practice attempts,
            and all saved preferences &amp; study plans.
          </p>
        </AppAlert>
        <TextField
          v-model="deleteConfirmText"
          :label="`Type ${detail.username} to confirm`"
          :placeholder="detail.username"
          autocomplete="off"
          required
        />
      </div>
      <template #footer>
        <AppButton variant="secondary" :disabled="deletingUser" @click="deleteModalOpen = false">
          Cancel
        </AppButton>
        <AppButton
          variant="destructive"
          :icon="Trash2"
          :loading="deletingUser"
          loading-text="Deleting…"
          :disabled="!canConfirmDelete"
          @click="confirmDeleteUser"
        >
          Delete Permanently
        </AppButton>
      </template>
    </AppModal>
  </template>
</template>

<style scoped>
.account-card {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-4);
  padding: var(--space-5) var(--space-6);
}
.account-card__status {
  display: flex;
  flex-direction: column;
  gap: var(--space-2);
  flex: 1 1 320px;
}
.account-card__badges {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.account-card__actions {
  display: flex;
  flex-wrap: wrap;
  gap: var(--space-2);
}
.stats-grid {
  display: grid;
  grid-template-columns: repeat(4, minmax(0, 1fr));
  gap: var(--space-4);
}
.block {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
  padding: var(--space-5) var(--space-6);
}
.block__title {
  display: inline-flex;
  align-items: center;
  gap: var(--space-2);
}
.list {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
}
.list-row {
  display: flex;
  align-items: center;
  justify-content: space-between;
  flex-wrap: wrap;
  gap: var(--space-3);
  padding: var(--space-3) 0;
  border-top: 1px solid var(--divider);
}
.list-row:first-child {
  border-top: 0;
  padding-top: 0;
}
.list-row__main {
  display: flex;
  flex-direction: column;
  gap: 3px;
  min-width: 0;
  flex: 1 1 280px;
}
.list-row__top {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2);
  font-size: 14px;
}
.attempt-score {
  display: flex;
  flex-direction: column;
  align-items: flex-end;
  gap: 2px;
  font-size: 15px;
}
.pw-form {
  display: flex;
  flex-direction: column;
  gap: var(--space-3);
}
.retry {
  margin-top: var(--space-3);
}
@media (max-width: 900px) {
  .stats-grid {
    grid-template-columns: repeat(2, minmax(0, 1fr));
  }
}
</style>
