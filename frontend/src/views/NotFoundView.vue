<script setup lang="ts">
import { ArrowLeft } from '@element-plus/icons-vue'
import BrandMark from '@/components/common/BrandMark.vue'
</script>

<template>
  <main class="not-found"><BrandMark /><div><span>404 / LOST IN WAREHOUSE</span><strong>找不到这个库位。</strong><p>你访问的页面可能已移动，返回系统入口继续探索。</p><RouterLink to="/"><ArrowLeft />返回首页</RouterLink></div></main>
</template>

<style scoped>
.not-found { display: grid; place-items: center; min-height: 100vh; padding: 30px; color: #193942; background: radial-gradient(circle, #edf3f0, #c8dcdc); text-align: center; }.not-found > div { display: grid; justify-items: center; margin-top: -15vh; }.not-found > div span { color: #d97843; font: 700 9px/1 var(--font-display); letter-spacing: .18em; }.not-found strong { margin-top: 20px; font: 700 clamp(42px, 7vw, 78px)/1 var(--font-display); letter-spacing: -.06em; }.not-found p { color: #647b81; font-size: 13px; }.not-found a { display: inline-flex; align-items: center; gap: 8px; margin-top: 18px; padding: 12px 16px; color: #eefcff; border-radius: 8px; background: #153943; font-size: 11px; text-decoration: none; }.not-found a svg { width: 14px; }
</style>
