<script setup lang="ts">
withDefaults(defineProps<{ compact?: boolean; showMark?: boolean }>(), {
  compact: false,
  showMark: true,
})
</script>

<template>
  <div class="logo">
    <svg
      v-if="showMark"
      class="logo__svg"
      viewBox="0 0 36 36"
      fill="none"
      xmlns="http://www.w3.org/2000/svg"
      aria-hidden="true"
    >
      <defs>
        <linearGradient id="studyhub-bg" x1="2" y1="2" x2="34" y2="34" gradientUnits="userSpaceOnUse">
          <stop offset="0%" stop-color="#1E3A8A" />
          <stop offset="100%" stop-color="#2563EB" />
        </linearGradient>
      </defs>
      <rect width="36" height="36" rx="10" fill="url(#studyhub-bg)" />
      <!-- Cap base beneath mortarboard -->
      <path
        d="M11.2 18.4V23C11.2 24.9 14.2 26.5 18 26.5C21.8 26.5 24.8 24.9 24.8 23V18.4L18 21.8L11.2 18.4Z"
        fill="#DBEAFE"
      />
      <!-- Mortarboard top -->
      <path
        d="M18 9.5L29 15L18 20.5L7 15L18 9.5Z"
        fill="#FFFFFF"
      />
      <!-- Gold tassel -->
      <path
        d="M18 14.8L27.4 16.2V22.8"
        stroke="#FBBF24"
        stroke-width="1.7"
        stroke-linecap="round"
        stroke-linejoin="round"
      />
      <circle cx="18" cy="14.8" r="1.2" fill="#FBBF24" />
      <circle cx="27.4" cy="24.2" r="1.5" fill="#FBBF24" />
    </svg>
    <span v-if="!compact" class="logo__text">
      <span class="logo__name">Study Hub</span>
      <span class="logo__tagline">Practice Workspace</span>
    </span>
    <span v-else class="visually-hidden">Study Hub</span>
  </div>
</template>

<style scoped>
.logo {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
}
.logo__svg {
  flex: none;
  width: 34px;
  height: 34px;
  border-radius: 10px;
  box-shadow: 0 2px 6px rgba(30, 58, 138, 0.22);
}
.logo__text {
  display: flex;
  flex-direction: column;
  min-width: 0;
  white-space: nowrap;
}
.logo__name {
  font-size: 16px;
  line-height: 20px;
  font-weight: 800;
  letter-spacing: -0.02em;
  color: var(--text-primary);
  overflow: hidden;
  text-overflow: ellipsis;
}
.logo__tagline {
  font-size: 11px;
  line-height: 14px;
  font-weight: 600;
  letter-spacing: 0.02em;
  color: var(--text-tertiary);
}
</style>
