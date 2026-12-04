<script setup lang="ts">
import { computed } from 'vue'
import { useRoute } from 'vue-router'
import { Hammer } from 'lucide-vue-next'
import AppButton from '@/components/ui/AppButton.vue'
import EmptyState from '@/components/ui/EmptyState.vue'
import PageHeader from '@/components/ui/PageHeader.vue'

// Temporary placeholder for pages scheduled in later phases.
const route = useRoute()
const PHASE: Record<string, string> = {
  take: 'Phase 2 (Practice Mode)',
  result: 'Phase 3 (Results & Review)',
  import: 'Phase 6 (Import & Polish)',
  settings: 'Phase 6 (Import & Polish)',
}
const phase = computed(() => PHASE[String(route.name)] ?? 'an upcoming phase')
</script>

<template>
  <PageHeader :title="route.meta.title ?? 'Coming Soon'" />
  <section class="panel">
    <EmptyState :icon="Hammer" title="This page is coming soon">
      This feature is scheduled for {{ phase }}.
      <template #action>
        <AppButton variant="secondary" :to="{ name: 'dashboard' }">Back to Dashboard</AppButton>
      </template>
    </EmptyState>
  </section>
</template>
