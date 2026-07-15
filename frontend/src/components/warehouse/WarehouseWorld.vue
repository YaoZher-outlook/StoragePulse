<script setup lang="ts">
import { computed, shallowRef } from 'vue'
import { useLoop } from '@tresjs/core'
import type { Group, Mesh } from 'three'
import type { Agv, Shelf, WarehouseStation, WarehouseTask } from '@/types/warehouse'
import AgvModel from './AgvModel.vue'

const props = withDefaults(defineProps<{ agvs?: Agv[]; shelves?: Shelf[]; tasks?: WarehouseTask[]; stations?: WarehouseStation[]; stage?: number; progress?: number }>(), {
  agvs: () => [], shelves: () => [], tasks: () => [], stations: () => [], stage: 0,
})

const toWorldX = (gridX: number) => (gridX / 31 - .5) * 18
const toWorldZ = (gridY: number) => (gridY / 21 - .5) * 13
const shelvesForScene = computed<Shelf[]>(() => props.shelves.length ? props.shelves : Array.from({ length: 24 }, (_, index) => ({
  id: `DEMO-${index}`, zone: 'DEMO', occupancy: 48 + index % 8 * 5, status: 'normal', temperature: 22,
  skuCount: 1, gridX: 6 + (index % 4) * 4, gridY: 3 + Math.floor(index / 4) * 3,
})))

const rackCells = computed(() => shelvesForScene.value.flatMap((shelf, shelfIndex) => Array.from({ length: 3 }, (_, level) => {
  const gridX = shelf.gridX ?? 6 + (shelfIndex % 4) * 4
  const gridY = shelf.gridY ?? 3 + Math.floor(shelfIndex / 4) * 3
  return {
    id: `${shelf.id}-${level}`,
    shelfIndex,
    level,
    position: [toWorldX(gridX), 0.65 + level * 1.25, toWorldZ(gridY)] as [number, number, number],
    color: shelf?.status === 'full' ? '#ff9d4d' : shelf?.status === 'warning' ? '#ffd166' : '#2f7d8c',
    occupancy: shelf?.occupancy ?? 40,
  }
})))

const routeSegments = computed(() => {
  const route = props.tasks.find((task) => ['ASSIGNED', 'RUNNING'].includes(task.status) && task.route?.length)?.route ?? []
  return route.slice(1).map((point, index) => {
    const previous = route[index]!
    const startX = toWorldX(previous[0]); const startZ = toWorldZ(previous[1])
    const endX = toWorldX(point[0]); const endZ = toWorldZ(point[1])
    const dx = endX - startX; const dz = endZ - startZ
    return { id: `route-${index}`, position: [(startX + endX) / 2, .08, (startZ + endZ) / 2] as [number, number, number], length: Math.hypot(dx, dz), rotation: -Math.atan2(dz, dx) }
  })
})

const displayAgvs = computed<Agv[]>(() => props.agvs.length ? props.agvs : Array.from({ length: 5 }, (_, index) => ({
  id: `demo-${index}`,
  name: `AGV ${index + 1}`,
  status: 'TO_PICK',
  battery: 80,
  x: 1,
  z: 2 + index * 2,
  speed: 1.4,
  updatedAt: '',
})))
const narrativeProgress = computed(() => props.progress === undefined
  ? Math.max(0, Math.min(1, props.stage / 3))
  : Math.max(0, Math.min(1, props.progress)))

function rackNarrativePosition(cell: (typeof rackCells.value)[number]): [number, number, number] {
  const explode = Math.max(0, (narrativeProgress.value - .56) / .44)
  const column = cell.shelfIndex % 4
  const row = Math.floor(cell.shelfIndex / 4)
  return [
    cell.position[0] + (column - 1.5) * explode * .16,
    cell.position[1] + cell.level * explode * .28,
    cell.position[2] + (row - 2.5) * explode * .1,
  ]
}

const scanPlane = shallowRef<Mesh | null>(null)
const signalCloud = shallowRef<Group | null>(null)
const signalNodes = Array.from({ length: 34 }, (_, index) => ({
  id: index,
  position: [
    ((index * 47) % 100) / 100 * 17 - 8.5,
    1.2 + ((index * 31) % 100) / 100 * 4.2,
    ((index * 73) % 100) / 100 * 11 - 5.5,
  ] as [number, number, number],
  size: .018 + (index % 4) * .007,
}))

const { onBeforeRender } = useLoop()
onBeforeRender(({ elapsed }) => {
  if (scanPlane.value) {
    scanPlane.value.position.x = -9 + (elapsed * 1.45) % 18
    const material = scanPlane.value.material
    if (!Array.isArray(material)) material.opacity = .055 + Math.sin(elapsed * 3.2) * .018
  }
  if (signalCloud.value) signalCloud.value.rotation.y = elapsed * .018
})
</script>

<template>
  <TresFog :args="['#041117', 12, 34]" />
  <TresAmbientLight :intensity="stage === 2 ? 0.62 : 0.82" color="#9ceffc" />
  <TresHemisphereLight :args="['#b8f7ff', '#061a21', 1.48]" />
  <TresDirectionalLight :position="[4, 13, 7]" :intensity="3.5" color="#d1faff" cast-shadow />
  <TresPointLight :position="[-7, 4, -3]" color="#22ddff" :intensity="stage === 1 ? 55 : 34" :distance="19" />
  <TresPointLight :position="[7, 3, 4]" color="#ff8a43" :intensity="stage === 2 ? 48 : 24" :distance="17" />
  <TresPointLight :position="[0, 6, -5]" color="#72ffcf" :intensity="12" :distance="14" />

  <TresMesh :position="[0, -0.15, 0]" receive-shadow>
    <TresBoxGeometry :args="[22, 0.25, 16]" />
    <TresMeshStandardMaterial color="#071b22" :roughness="0.72" :metalness="0.38" />
  </TresMesh>

  <TresGridHelper :args="[22, 44, '#2f8292', '#123b46']" :position="[0, 0.01, 0]" />

  <TresMesh :position="[0, 4.7 + narrativeProgress * 4.5, 0]" :rotation="[-Math.PI / 2, 0, 0]">
    <TresPlaneGeometry :args="[19, 13]" />
    <TresMeshBasicMaterial color="#75e8f6" transparent :opacity="Math.max(0, .1 * (1 - narrativeProgress))" :depth-write="false" />
  </TresMesh>

  <TresMesh ref="scanPlane" :position="[-9, 2.7, 0]" :rotation="[0, Math.PI / 2, 0]">
    <TresPlaneGeometry :args="[13, 5.5]" />
    <TresMeshBasicMaterial color="#45e5ff" transparent :opacity="0.065" :depth-write="false" />
  </TresMesh>

  <TresGroup ref="signalCloud">
    <TresMesh v-for="node in signalNodes" :key="node.id" :position="node.position">
      <TresSphereGeometry :args="[node.size, 8, 6]" />
      <TresMeshBasicMaterial :color="node.id % 5 === 0 ? '#ff9d5c' : '#78efff'" transparent :opacity="node.id % 3 === 0 ? .8 : .42" />
    </TresMesh>
  </TresGroup>

  <TresMesh v-for="segment in routeSegments" :key="segment.id" :position="segment.position" :rotation="[0, segment.rotation, 0]">
    <TresBoxGeometry :args="[segment.length, 0.035, 0.075]" />
    <TresMeshBasicMaterial color="#ff9a52" transparent :opacity=".92" />
  </TresMesh>

  <TresGroup v-for="cell in rackCells" :key="cell.id" :position="rackNarrativePosition(cell)">
    <TresMesh cast-shadow>
      <TresBoxGeometry :args="[0.5, 0.82, 0.42]" />
      <TresMeshStandardMaterial :color="cell.color" emissive="#0a5361" :emissive-intensity=".9" :roughness="0.42" :metalness="0.5" />
    </TresMesh>
    <TresMesh>
      <TresBoxGeometry :args="[0.52, 0.84, 0.44]" />
      <TresMeshBasicMaterial color="#42d8ed" wireframe transparent :opacity=".28" />
    </TresMesh>
    <TresMesh :position="[0, 0, 0.216]">
      <TresPlaneGeometry :args="[0.34 * cell.occupancy / 100, 0.045]" />
      <TresMeshBasicMaterial color="#b3f7ff" />
    </TresMesh>
  </TresGroup>

  <AgvModel v-for="agv in displayAgvs" :key="agv.id" :agv="agv" />

  <TresGroup v-for="station in stations" :key="station.id" :position="[toWorldX(station.gridX ?? 1), 0.25, toWorldZ(station.gridY ?? 18)]">
    <TresMesh>
      <TresCylinderGeometry :args="[0.72, 0.82, 0.32, 20]" />
      <TresMeshStandardMaterial color="#dc6f32" emissive="#7d2a0d" :emissive-intensity=".7" :metalness="0.55" />
    </TresMesh>
    <TresMesh :position="[0, .19, 0]" :rotation="[-Math.PI / 2, 0, 0]">
      <TresRingGeometry :args="[.86, 1.02, 32]" />
      <TresMeshBasicMaterial color="#ffb16e" transparent :opacity=".74" />
    </TresMesh>
    <TresPointLight :position="[0, 1, 0]" color="#ff9f5b" :intensity="6" :distance="4" />
  </TresGroup>

  <TresMesh :position="[-9.1, 0.7, 0]">
    <TresBoxGeometry :args="[0.12, 1.4, 13]" />
    <TresMeshStandardMaterial color="#123b45" emissive="#082831" :emissive-intensity=".5" />
  </TresMesh>
  <TresMesh :position="[9.1, 0.7, 0]">
    <TresBoxGeometry :args="[0.12, 1.4, 13]" />
    <TresMeshStandardMaterial color="#123b45" emissive="#082831" :emissive-intensity=".5" />
  </TresMesh>
</template>
