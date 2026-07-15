<script setup lang="ts">
import { computed } from 'vue'
import { TresCanvas } from '@tresjs/core'
import { OrbitControls } from '@tresjs/cientos'
import WarehouseWorld from './WarehouseWorld.vue'
import type { Agv, Shelf, WarehouseStation, WarehouseTask } from '@/types/warehouse'

const props = withDefaults(defineProps<{
  agvs?: Agv[]
  shelves?: Shelf[]
  tasks?: WarehouseTask[]
  stations?: WarehouseStation[]
  stage?: number
  progress?: number
  interactive?: boolean
  transparent?: boolean
  autoRotate?: boolean
}>(), { agvs: () => [], shelves: () => [], tasks: () => [], stations: () => [], stage: 0, interactive: true, transparent: false })

const cameraPosition = computed<[number, number, number]>(() => {
  const positions: [number, number, number][] = [[12, 9, 15], [7, 6, 13], [-10, 7, 13], [0, 13, 15]]
  if (props.progress === undefined || !Number.isFinite(props.progress)) return positions[props.stage % positions.length] ?? positions[0]!
  const scaled = Math.max(0, Math.min(1, props.progress)) * (positions.length - 1)
  const from = positions[Math.floor(scaled)] ?? positions[0]!
  const to = positions[Math.min(positions.length - 1, Math.ceil(scaled))] ?? from
  const mix = scaled - Math.floor(scaled)
  const eased = mix * mix * (3 - 2 * mix)
  return from.map((value, index) => value + (to[index]! - value) * eased) as [number, number, number]
})
const shouldAutoRotate = computed(() => props.autoRotate ?? !props.interactive)
</script>

<template>
  <div class="warehouse-scene" :class="{ 'warehouse-scene--interactive': interactive }">
    <TresCanvas
      :clear-color="transparent ? '#00000000' : '#06151c'"
      :alpha="transparent"
      :shadows="true"
      :dpr="[1, 1.6]"
      power-preference="high-performance"
    >
      <TresPerspectiveCamera :position="cameraPosition" :fov="42" :near="0.1" :far="100" />
      <WarehouseWorld :agvs="agvs" :shelves="shelves" :tasks="tasks" :stations="stations" :stage="stage" :progress="progress" />
      <OrbitControls
        :target="[0, 1.3, 0]"
        :enable-pan="false"
        :enable-zoom="interactive"
        :enable-rotate="interactive"
        :auto-rotate="shouldAutoRotate"
        :auto-rotate-speed="0.45"
        :min-distance="9"
        :max-distance="28"
        :max-polar-angle="1.42"
      />
    </TresCanvas>
    <div class="warehouse-scene__overlay">
      <span><i /> DIGITAL TWIN LIVE</span>
      <small v-if="interactive">拖拽旋转 · 滚轮缩放</small>
    </div>
  </div>
</template>

<style scoped>
.warehouse-scene { position: relative; width: 100%; height: 100%; min-height: 320px; overflow: hidden; border-radius: inherit; background: radial-gradient(circle at 52% 44%, #12333d 0, #071820 48%, #030d12 100%); }
.warehouse-scene :deep(canvas) { display: block; width: 100% !important; height: 100% !important; }
.warehouse-scene__overlay { position: absolute; inset: 16px 18px auto; display: flex; justify-content: space-between; align-items: center; pointer-events: none; }
.warehouse-scene__overlay span { display: inline-flex; align-items: center; gap: 7px; padding: 7px 9px; color: #c5f3fa; border: 1px solid rgba(86, 213, 235, .23); border-radius: 6px; background: rgba(4, 21, 28, .66); backdrop-filter: blur(10px); font: 700 8px/1 var(--font-display); letter-spacing: .14em; }
.warehouse-scene__overlay i { width: 6px; height: 6px; border-radius: 50%; background: #16bd86; box-shadow: 0 0 8px #16bd86; }
.warehouse-scene__overlay small { color: #73949e; font-size: 9px; }
</style>
