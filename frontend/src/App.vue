<script setup lang="ts">
import { computed } from 'vue'
import { RouterView, useRoute } from 'vue-router'
import AppLayout from '@/layouts/AppLayout.vue'
import ToastHost from '@/components/ui/ToastHost.vue'

const route = useRoute()
const bareLayout = computed(() => Boolean(route.meta.bareLayout))
</script>

<template>
  <RouterView v-if="bareLayout" />
  <AppLayout v-else>
    <RouterView />
  </AppLayout>
  <ToastHost />
</template>
