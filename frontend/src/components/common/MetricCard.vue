<script setup lang="ts">
import type { Component } from 'vue'

withDefaults(defineProps<{
  label: string
  value: string | number
  unit?: string
  trend?: string
  tone?: 'cyan' | 'orange' | 'green' | 'violet'
  icon?: Component
}>(), { unit: '', trend: '', tone: 'cyan', icon: undefined })
</script>

<template>
  <article class="metric-card" :class="`metric-card--${tone}`">
    <div class="metric-card__top">
      <span>{{ label }}</span>
      <div v-if="icon" class="metric-card__icon"><component :is="icon" /></div>
    </div>
    <div class="metric-card__value">{{ value }}<small v-if="unit">{{ unit }}</small></div>
    <div v-if="trend" class="metric-card__trend"><i />{{ trend }}</div>
  </article>
</template>

<style scoped>
.metric-card { position: relative; overflow: hidden; min-height: 132px; padding: 20px; border: 1px solid var(--line); border-radius: var(--radius-lg); background: var(--panel); box-shadow: var(--shadow-card); }
.metric-card::after { content: ''; position: absolute; inset: auto -24px -44px auto; width: 110px; height: 110px; border-radius: 50%; background: var(--tone); filter: blur(36px); opacity: .12; }
.metric-card--cyan { --tone: #16c6e8; }
.metric-card--orange { --tone: #ff9f43; }
.metric-card--green { --tone: #36c98f; }
.metric-card--violet { --tone: #8d7cff; }
.metric-card__top { display: flex; justify-content: space-between; align-items: center; color: var(--ink-muted); font-size: 13px; }
.metric-card__icon { display: grid; place-items: center; width: 32px; height: 32px; color: var(--tone); border-radius: 10px; background: color-mix(in srgb, var(--tone) 12%, transparent); }
.metric-card__icon :deep(svg) { width: 17px; height: 17px; }
.metric-card__value { margin-top: 16px; color: var(--ink-strong); font: 680 30px/1 var(--font-display); letter-spacing: -.04em; }
.metric-card__value small { margin-left: 5px; color: var(--ink-muted); font: 500 12px/1 var(--font-body); }
.metric-card__trend { display: flex; align-items: center; gap: 6px; margin-top: 12px; color: var(--ink-muted); font-size: 11px; }
.metric-card__trend i { width: 6px; height: 6px; border-radius: 50%; background: var(--tone); box-shadow: 0 0 10px var(--tone); }
</style>
