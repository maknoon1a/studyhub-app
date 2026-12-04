<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import AppSidebar from './AppSidebar.vue'
import AppTopbar from './AppTopbar.vue'
import ReleaseUpdateModal from '@/components/layout/ReleaseUpdateModal.vue'

const route = useRoute()

const drawerId = 'menu-utama'
const drawerOpen = ref(false)

function closeDrawer(returnFocus = true) {
  if (!drawerOpen.value) return
  drawerOpen.value = false
  if (returnFocus) {
    nextTick(() => document.querySelector<HTMLElement>('.topbar__menu')?.focus())
  }
}

function toggleDrawer() {
  drawerOpen.value = !drawerOpen.value
  if (drawerOpen.value) {
    nextTick(() =>
      document
        .querySelector<HTMLElement>(`#${drawerId} .sidebar__toggle, #${drawerId} .sidebar__flat`)
        ?.focus(),
    )
  }
}

function onKeydown(event: KeyboardEvent) {
  if (event.key === 'Escape' && drawerOpen.value) closeDrawer()
}

watch(
  () => route.fullPath,
  () => closeDrawer(false),
)

onMounted(() => document.addEventListener('keydown', onKeydown))
onBeforeUnmount(() => document.removeEventListener('keydown', onKeydown))
</script>

<template>
  <div class="shell">
    <a class="skip-link" href="#konten">Lewati ke konten</a>
    <AppSidebar :id="drawerId" :drawer-open="drawerOpen" @close="closeDrawer()" />
    <div v-if="drawerOpen" class="shell__scrim" aria-hidden="true" @click="closeDrawer()" />
    <div class="shell__main">
      <AppTopbar :drawer-id="drawerId" :drawer-open="drawerOpen" @toggle-menu="toggleDrawer" />
      <main id="konten" class="shell__content" tabindex="-1">
        <slot />
      </main>
    </div>
    <ReleaseUpdateModal />
  </div>
</template>

<style scoped>
.shell {
  display: grid;
  grid-template-columns: var(--sidebar-width) minmax(0, 1fr);
  min-height: 100dvh;
}
@media (min-width: 1024px) {
  .shell > :deep(.sidebar) {
    position: sticky;
    top: 0;
  }
}
.shell__main {
  display: flex;
  flex-direction: column;
  min-width: 0;
}
.shell__content {
  flex: 1 1 auto;
  display: flex;
  flex-direction: column;
  gap: var(--space-6);
  width: 100%;
  padding: var(--space-8) var(--space-8) var(--space-12);
}
.shell__content:focus {
  outline: none;
}
.skip-link {
  position: absolute;
  left: var(--space-4);
  top: -100px;
  z-index: 100;
  display: inline-flex;
  align-items: center;
  min-height: 44px;
  padding: 0 var(--space-4);
  border-radius: var(--radius-md);
  background: var(--action-primary);
  color: var(--text-on-primary);
  font-weight: 600;
}
.skip-link:focus {
  top: var(--space-4);
  color: var(--text-on-primary);
}
.shell__scrim {
  display: none;
}

@media (max-width: 1023px) {
  .shell {
    grid-template-columns: minmax(0, 1fr);
  }
  .shell__scrim {
    display: block;
    position: fixed;
    inset: 0;
    z-index: 40;
    background: rgba(26, 31, 43, 0.48);
  }
  .shell__content {
    padding: var(--space-6) var(--space-6) var(--space-10);
  }
}
@media (max-width: 640px) {
  .shell__content {
    padding: var(--space-5) var(--space-4) var(--space-10);
    gap: var(--space-5);
  }
}
</style>
