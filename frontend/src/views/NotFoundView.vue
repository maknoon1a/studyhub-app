<script setup lang="ts">
import { SearchX } from 'lucide-vue-next'
import StatusPage from '@/components/ui/StatusPage.vue'
</script>

<template>
  <StatusPage
    code="404"
    :icon="SearchX"
    title="Halaman tidak ditemukan"
    action-label="Kembali ke Dashboard"
    :action-to="{ name: 'dashboard' }"
  >
    Alamat yang kamu buka tidak ada atau sudah dipindahkan.
  </StatusPage>
</template>
