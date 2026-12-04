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
  take: 'Phase 2 (Mode Take)',
  result: 'Phase 3 (Hasil & Review)',
  import: 'Phase 6 (Import & Polishing)',
  settings: 'Phase 6 (Import & Polishing)',
}
const phase = computed(() => PHASE[String(route.name)] ?? 'phase berikutnya')
</script>

<template>
  <PageHeader :title="route.meta.title ?? 'Segera hadir'" />
  <section class="panel">
    <EmptyState :icon="Hammer" title="Halaman ini dibangun di fase berikutnya">
      Fitur ini dijadwalkan pada {{ phase }} sesuai rencana implementasi.
      <template #action>
        <AppButton variant="secondary" :to="{ name: 'dashboard' }">Kembali ke Dashboard</AppButton>
      </template>
    </EmptyState>
  </section>
</template>
