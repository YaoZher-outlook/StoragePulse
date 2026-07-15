<script setup lang="ts">
import { RouterView } from 'vue-router'
import AppShell from '@/layouts/AppShell.vue'
</script>

<template>
  <RouterView v-slot="{ Component, route }">
    <AppShell v-if="route.meta.shell">
      <Transition name="route-fade" mode="out-in">
        <component :is="Component" :key="String(route.name)" />
      </Transition>
    </AppShell>
    <Transition v-else name="route-fade" mode="out-in">
      <component :is="Component" :key="String(route.name)" />
    </Transition>
  </RouterView>
</template>
