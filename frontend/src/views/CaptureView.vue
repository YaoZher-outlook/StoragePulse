<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { ArrowLeft, Camera, VideoPlay } from '@element-plus/icons-vue'
import BrandMark from '@/components/common/BrandMark.vue'
import WarehouseScene from '@/components/warehouse/WarehouseScene.vue'
import type { Agv, Shelf, WarehouseStation, WarehouseTask } from '@/types/warehouse'

const FRAME_COUNT = 48
const route = useRoute()
const frame = ref(Math.max(1, Math.min(FRAME_COUNT, Number(route.query.frame) || 1)))
const playing = ref(false)
const captureMode = computed(() => route.query.capture === '1')
const progress = computed(() => (frame.value - 1) / (FRAME_COUNT - 1))
const stage = computed(() => Math.min(3, Math.floor(progress.value * 4)))
let timer: number | undefined
let readyTimer: number | undefined

const shelves: Shelf[] = Array.from({ length: 24 }, (_, index) => ({
  id: `${String.fromCharCode(65 + Math.floor(index / 8))}-${String(index % 8 + 1).padStart(2, '0')}`,
  zone: `${String.fromCharCode(65 + Math.floor(index / 8))} 区`,
  occupancy: 42 + (index * 11) % 54,
  status: (index * 11) % 54 > 48 ? 'warning' : 'normal',
  temperature: 21.5,
  skuCount: 1,
  gridX: 6 + (index % 4) * 4,
  gridY: 3 + Math.floor(index / 4) * 3,
}))
const stations: WarehouseStation[] = [
  { id: '1', code: 'ST-IN-01', name: '入库工作站', gridX: 1, gridY: 18 },
  { id: '2', code: 'ST-OUT-01', name: '出库工作站', gridX: 30, gridY: 18 },
]
const agvs = computed<Agv[]>(() => Array.from({ length: 5 }, (_, index) => ({
  id: `AGV-${String(index + 1).padStart(2, '0')}`,
  name: `搬运机器人 ${index + 1}`,
  status: index === 4 ? 'IDLE' : index === 1 && progress.value > .62 ? 'FAULT' : index % 2 ? 'TO_PICK' : 'TO_STATION',
  battery: 96 - index * 7 - progress.value * 9,
  x: index === 4 ? 1 : 2 + ((progress.value * 27 + index * 5) % 28),
  z: 2 + index * 3.4,
  speed: index === 4 ? 0 : 1.4,
  updatedAt: '2026-07-14T10:00:00Z',
})))
const tasks = computed<WarehouseTask[]>(() => [{
  id: 'CAPTURE-TASK', type: 'transfer', origin: 'A-01', destination: 'ST-OUT-01', priority: 'high',
  status: 'RUNNING', progress: Math.round(progress.value * 100), agvId: 'AGV-01', createdAt: '2026-07-14T10:00:00Z',
  route: [[1, 2], [3, 2], [5, 2], [5, 5], [5, 8], [5, 11], [5, 14], [5, 18], [10, 18], [15, 18], [20, 18], [25, 18], [30, 18]],
}])

function markReady() {
  if (readyTimer) window.clearTimeout(readyTimer)
  window.__STORAGEPULSE_CAPTURE_READY__ = 0
  readyTimer = window.setTimeout(() => { window.__STORAGEPULSE_CAPTURE_READY__ = frame.value }, 900)
}

function seek(value: number) {
  frame.value = Math.max(1, Math.min(FRAME_COUNT, value))
}

function togglePlay() {
  playing.value = !playing.value
  if (timer) window.clearInterval(timer)
  if (!playing.value) return
  timer = window.setInterval(() => seek(frame.value >= FRAME_COUNT ? 1 : frame.value + 1), 1000 / 12)
}

function captureCurrent() {
  const canvas = document.querySelector<HTMLCanvasElement>('#capture-frame canvas')
  canvas?.toBlob((blob) => {
    if (!blob) return
    const link = document.createElement('a')
    link.href = URL.createObjectURL(blob)
    link.download = `${String(frame.value).padStart(4, '0')}.png`
    link.click()
    URL.revokeObjectURL(link.href)
  })
}

watch(frame, markReady)
onMounted(markReady)
onBeforeUnmount(() => {
  if (timer) window.clearInterval(timer)
  if (readyTimer) window.clearTimeout(readyTimer)
})
</script>

<template>
  <main class="capture-page" :class="{ 'capture-page--headless': captureMode }">
    <header v-if="!captureMode"><RouterLink to="/"><BrandMark inverted /></RouterLink><div><span>INTERNAL TOOL / FRAME LAB</span><h1>滚动序列捕获工作台</h1></div><RouterLink class="back" to="/"><ArrowLeft />返回 Landing</RouterLink></header>
    <section id="capture-frame" class="capture-stage" :class="{ 'capture-stage--headless': captureMode }">
      <WarehouseScene :agvs="agvs" :shelves="shelves" :tasks="tasks" :stations="stations" :stage="stage" :progress="progress" :interactive="false" :auto-rotate="false" />
      <div class="capture-overlay"><span>FRAME {{ String(frame).padStart(2, '0') }} / {{ FRAME_COUNT }}</span><strong>STORAGEPULSE · DIGITAL TWIN</strong></div>
    </section>
    <section v-if="!captureMode" class="capture-controls">
      <div class="frame-readout"><small>CURRENT FRAME</small><strong>{{ String(frame).padStart(2, '0') }}<span>/ {{ FRAME_COUNT }}</span></strong></div>
      <div class="scrubber"><input :value="frame" type="range" min="1" :max="FRAME_COUNT" step="1" @input="seek(Number(($event.target as HTMLInputElement).value))" /><div><span>FRAME 01</span><span>FRAME {{ FRAME_COUNT }}</span></div></div>
      <button class="play" type="button" @click="togglePlay"><VideoPlay />{{ playing ? '暂停预览' : '12 FPS 预览' }}</button>
      <button class="capture" type="button" @click="captureCurrent"><Camera />导出当前 PNG</button>
    </section>
    <aside v-if="!captureMode"><strong>CAPTURE PIPELINE</strong><p><code>pnpm capture:frames</code> 会逐一访问 <code>/capture?capture=1&frame=1..48</code>，用系统 Edge 截取同一 TresJS 场景，并输出 1600×900、质量 75 的 WebP。</p></aside>
  </main>
</template>

<style scoped>
.capture-page { min-height: 100vh; padding: 24px 4vw 40px; color: #eafaff; background: #071820; }
.capture-page--headless { width: 1600px; height: 900px; min-height: 900px; padding: 0; overflow: hidden; }
.capture-page > header { display: grid; grid-template-columns: 1fr auto 1fr; align-items: center; max-width: 1320px; margin: auto; padding-bottom: 22px; }.capture-page > header > a { text-decoration: none; }.capture-page > header > div { text-align: center; }.capture-page > header span { color: #4dbed4; font: 700 7px/1 var(--font-display); letter-spacing: .17em; }.capture-page h1 { margin: 6px 0 0; font: 640 18px/1 var(--font-display); }.back { justify-self: end; display: flex; align-items: center; gap: 7px; color: #8aa6b0; font-size: 10px; }.back svg { width: 13px; }
.capture-stage { position: relative; max-width: 1320px; height: min(68vh, 760px); min-height: 470px; margin: auto; overflow: hidden; border: 1px solid #24424d; border-radius: 15px; background: #e7eeee; box-shadow: 0 30px 90px rgba(0,0,0,.28); }.capture-stage :deep(.warehouse-scene) { width: 100%; height: 100%; min-height: 100%; border-radius: 0; }.capture-stage--headless { width: 1600px; max-width: none; height: 900px; min-height: 900px; border: 0; border-radius: 0; }
.capture-overlay { position: absolute; z-index: 3; inset: auto 28px 24px; display: flex; justify-content: space-between; color: #183b45; font: 700 9px/1 var(--font-display); letter-spacing: .15em; pointer-events: none; }.capture-overlay strong { color: #e0743d; }
.capture-controls { display: grid; grid-template-columns: 120px 1fr auto auto; align-items: center; gap: 22px; max-width: 1320px; margin: 14px auto 0; padding: 15px 18px; border: 1px solid #24404a; border-radius: 12px; background: #0d222b; }.frame-readout { display: grid; gap: 5px; }.frame-readout small { color: #6f8d97; font: 700 7px/1 var(--font-display); letter-spacing: .12em; }.frame-readout strong { font: 700 24px/1 var(--font-display); }.frame-readout strong span { color: #66818b; font-size: 9px; }.scrubber input { width: 100%; accent-color: #35c4dd; }.scrubber div { display: flex; justify-content: space-between; color: #58737d; font: 600 7px/1 var(--font-display); }.capture-controls button { display: flex; align-items: center; gap: 7px; min-height: 38px; padding: 0 13px; color: #bdd1d8; border: 1px solid #2a4b57; border-radius: 8px; background: #142e38; font-size: 9px; cursor: pointer; }.capture-controls button svg { width: 14px; }.capture-controls .capture { color: #08202a; border-color: #54d0e5; background: #54d0e5; font-weight: 650; }
.capture-page aside { display: flex; align-items: baseline; gap: 20px; max-width: 1320px; margin: 16px auto 0; color: #708c96; font-size: 9px; line-height: 1.6; }.capture-page aside strong { flex: none; color: #4dbed4; font: 700 7px/1 var(--font-display); letter-spacing: .13em; }.capture-page aside p { margin: 0; }.capture-page code { color: #b9d8df; }
@media (max-width: 760px) { .capture-page > header { grid-template-columns: 1fr auto; }.capture-page > header > div { display: none; }.capture-controls { grid-template-columns: 1fr 1fr; }.scrubber { grid-column: 1/-1; grid-row: 1; }.capture-page aside { align-items: flex-start; flex-direction: column; gap: 7px; } }
</style>
