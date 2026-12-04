<script setup lang="ts">
defineProps<{ title: string; subtitle?: string }>()
</script>

<template>
  <header class="page-header">
    <div class="page-header__text">
      <div v-if="$slots.badge" class="page-header__title">
        <h1 class="t-h1">{{ title }}</h1>
        <slot name="badge" />
      </div>
      <h1 v-else class="t-h1">{{ title }}</h1>
      <p v-if="subtitle" class="t-body t-secondary">{{ subtitle }}</p>
    </div>
    <div v-if="$slots.actions" class="page-header__actions"><slot name="actions" /></div>
  </header>
</template>

<style scoped>
.page-header {
  display: flex;
  align-items: flex-end;
  flex-wrap: wrap;
  gap: var(--space-4);
}
.page-header__text {
  flex: 1 1 280px;
  min-width: 0;
  display: flex;
  flex-direction: column;
  gap: var(--space-1);
}
.page-header__title {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-3);
}
.page-header__actions {
  display: flex;
  flex-wrap: wrap;
  justify-content: flex-end;
  gap: var(--space-3);
}
@media (max-width: 640px) {
  /* Tombol ditumpuk penuh; urutan dibalik supaya aksi Primary (terakhir di DOM) berada di atas. */
  .page-header__actions {
    width: 100%;
    flex-direction: column-reverse;
  }
  .page-header__actions :deep(.btn) {
    width: 100%;
  }
}
</style>
