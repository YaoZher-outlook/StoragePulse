<script setup lang="ts">
withDefaults(defineProps<{ compact?: boolean; inverted?: boolean }>(), { compact: false, inverted: false })
</script>

<template>
  <div class="brand" :class="{ compact, inverted }" aria-label="StoragePulse">
    <svg class="brand__icon" viewBox="0 0 44 44" fill="none" aria-hidden="true">
      <path d="M8 13.5 22 6l14 7.5v17L22 38 8 30.5v-17Z" stroke="currentColor" stroke-width="2.5" />
      <path d="m8 14 14 8 14-8M22 22v16" stroke="currentColor" stroke-width="2.5" />
      <path d="m13 26 5-3 4 2.5 5-8 4 4" stroke="#59e1ff" stroke-width="2.5" stroke-linecap="round" stroke-linejoin="round" />
    </svg>
    <div v-if="!compact" class="brand__copy">
      <strong>Storage<span>Pulse</span></strong>
      <small>WAREHOUSE INTELLIGENCE</small>
    </div>
  </div>
</template>

<style scoped>
.brand { display: inline-flex; align-items: center; gap: 11px; color: var(--ink-strong); }
.brand__icon { width: 40px; height: 40px; color: #1a5163; flex: none; }
.brand__copy { display: grid; gap: 1px; }
.brand strong { font: 720 20px/1 var(--font-display); letter-spacing: -0.04em; }
.brand strong span { color: var(--cyan-600); }
.brand small { color: var(--ink-muted); font: 600 7px/1.2 var(--font-display); letter-spacing: .19em; }
.brand.inverted { color: #f4fbff; }
.brand.inverted .brand__icon { color: #dff9ff; }
.brand.inverted small { color: #8ba7b2; }
.brand.compact .brand__icon { width: 36px; height: 36px; }
</style>
