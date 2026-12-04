import { ref } from 'vue'
import type { RouteLocationRaw } from 'vue-router'

export interface CrumbItem {
  label: string
  to?: RouteLocationRaw
}

// Detail pages can replace the static breadcrumb from route meta with real data.
// Cleared on every route change (see router/index.ts).
const override = ref<CrumbItem[] | null>(null)

export function useBreadcrumb() {
  return {
    override,
    set: (crumbs: CrumbItem[]) => {
      override.value = crumbs
    },
    reset: () => {
      override.value = null
    },
  }
}
