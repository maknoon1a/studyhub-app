<script setup lang="ts">
import { SearchX } from 'lucide-vue-next'
import StatusPage from '@/components/ui/StatusPage.vue'
</script>

<template>
  <StatusPage
    code="404"
    :icon="SearchX"
    title="Page not found"
    action-label="Back to Dashboard"
    :action-to="{ name: 'dashboard' }"
  >
    The page you are looking for doesn't exist or has been moved.
  </StatusPage>
</template>
