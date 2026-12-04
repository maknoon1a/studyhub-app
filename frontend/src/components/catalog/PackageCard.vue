<script setup lang="ts">
import { computed } from 'vue'
import { Clock, FileText } from 'lucide-vue-next'
import type { PackageSummary } from '@/schemas/package.schema'
import AppButton from '@/components/ui/AppButton.vue'
import { persen } from '@/utils/format'

const props = defineProps<{ pkg: PackageSummary; courseSlug: string }>()

const detailRoute = computed(() => ({
  name: 'section-detail',
  params: { course: props.courseSlug, section: props.pkg.section, packageId: props.pkg.id },
}))

const materialSummary = computed(() => {
  if (props.pkg.topics?.length) {
    return props.pkg.topics.join(' · ')
  }
  return props.pkg.description || 'Latihan soal terstruktur'
})
</script>

<template>
  <article class="panel pkg">
    <div class="pkg__body">
      <RouterLink :to="detailRoute" class="pkg__title" :title="pkg.title">
        {{ pkg.title }}
      </RouterLink>
      <p class="pkg__topics" :title="materialSummary">
        {{ materialSummary }}
      </p>
    </div>

    <footer class="pkg__foot">
      <div class="pkg__meta">
        <span>
          <FileText :size="14" :stroke-width="1.75" aria-hidden="true" />
          {{ pkg.questionCount }} soal
        </span>
        <span>
          <Clock :size="14" :stroke-width="1.75" aria-hidden="true" />
          {{ pkg.suggestedMinutes }} mnt
        </span>
        <span v-if="pkg.bestScorePercent !== null" class="pkg__score">
          {{ persen(pkg.bestScorePercent) }}
        </span>
      </div>

      <div class="pkg__actions">
        <AppButton
          v-if="pkg.inProgressAttemptId"
          size="sm"
          :to="{ name: 'take', params: { attemptId: pkg.inProgressAttemptId } }"
        >
          Lanjut
        </AppButton>
        <AppButton
          size="sm"
          :variant="pkg.inProgressAttemptId ? 'secondary' : 'primary'"
          :to="detailRoute"
        >
          Buka
        </AppButton>
      </div>
    </footer>
  </article>
</template>

<style scoped>
.pkg {
  display: flex;
  flex-direction: column;
  justify-content: space-between;
  gap: var(--space-3);
  padding: var(--space-4);
  min-width: 0;
  height: 100%;
}
.pkg__body {
  display: flex;
  flex-direction: column;
  gap: 6px;
  min-width: 0;
}
.pkg__title {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 15px;
  line-height: 21px;
  font-weight: 700;
  color: var(--text-primary);
  text-decoration: none;
}
.pkg__title:hover {
  color: var(--action-primary);
  text-decoration: underline;
}
.pkg__topics {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  font-size: 13px;
  line-height: 18px;
  color: var(--text-secondary);
}
.pkg__foot {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-2);
  padding-top: var(--space-3);
  border-top: 1px solid var(--divider);
}
.pkg__meta {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-2) var(--space-3);
  font-size: 12px;
  line-height: 16px;
  font-weight: 600;
  color: var(--text-secondary);
  font-variant-numeric: tabular-nums;
}
.pkg__meta > span {
  display: inline-flex;
  align-items: center;
  gap: 4px;
}
.pkg__score {
  color: var(--action-primary);
}
.pkg__actions {
  display: flex;
  align-items: center;
  gap: 6px;
  flex: none;
}
</style>
