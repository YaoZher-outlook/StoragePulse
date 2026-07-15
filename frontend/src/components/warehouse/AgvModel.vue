<script setup lang="ts">
import { computed, shallowRef } from 'vue'
import { useLoop } from '@tresjs/core'
import { Vector3, type Group, type Mesh } from 'three'
import type { Agv } from '@/types/warehouse'

const props = defineProps<{ agv: Agv }>()
const group = shallowRef<Group | null>(null)
const beacon = shallowRef<Mesh | null>(null)
const scanner = shallowRef<Group | null>(null)
const faultRing = shallowRef<Mesh | null>(null)
let initialized = false

const target = computed(() => new Vector3(
  (props.agv.x / 31 - 0.5) * 18,
  0.28,
  (props.agv.z / 21 - 0.5) * 13,
))
const active = computed(() => ['TO_PICK', 'PICKING', 'TO_STATION'].includes(props.agv.status))
const bodyColor = computed(() => props.agv.status === 'FAULT' ? '#ee5466' : props.agv.status === 'IDLE' ? '#ff9d4d' : props.agv.status === 'OFFLINE' ? '#72868d' : '#0fc8e8')
const isDemo = computed(() => String(props.agv.id).startsWith('demo-'))
const demoOffset = computed(() => Number(String(props.agv.id).replace(/\D/g, '')) || 0)

const { onBeforeRender } = useLoop()
onBeforeRender(({ delta, elapsed }) => {
  if (!group.value) return
  if (isDemo.value) {
    const lane = demoOffset.value % 5
    const phase = elapsed * (.34 + lane * .018) + lane * 1.8
    const x = -7.7 + ((phase * 2.8) % 15.4)
    const z = -4.9 + lane * 2.35 + Math.sin(phase * .7) * .18
    group.value.position.set(x, .28, z)
    group.value.rotation.y = 0
  } else if (!initialized) {
    group.value.position.copy(target.value)
    initialized = true
  } else {
    // 对 5 Hz 遥测目标做指数平滑，避免 WebSocket 坐标跳变。
    group.value.position.lerp(target.value, 1 - Math.exp(-Math.min(delta, .1) * 7.5))
  }
  if (beacon.value) beacon.value.scale.setScalar(active.value ? 1 + Math.sin(elapsed * 7) * .22 : 1)
  if (scanner.value) scanner.value.rotation.y = elapsed * 2.4
  if (faultRing.value) {
    const pulse = 1 + ((elapsed * 1.7) % 1) * 1.8
    faultRing.value.scale.setScalar(pulse)
    const material = faultRing.value.material
    if (!Array.isArray(material)) material.opacity = props.agv.status === 'FAULT' ? Math.max(0, .7 - (pulse - 1) * .35) : 0
  }
})
</script>

<template>
  <TresGroup ref="group">
    <TresMesh cast-shadow :position="[0, .02, 0]">
      <TresBoxGeometry :args="[.82, .3, .56]" />
      <TresMeshStandardMaterial :color="bodyColor" :emissive="bodyColor" :emissive-intensity=".23" :metalness="0.62" :roughness="0.28" />
    </TresMesh>
    <TresMesh :position="[-.02, .22, 0]">
      <TresBoxGeometry :args="[.42, .13, .38]" />
      <TresMeshStandardMaterial color="#102d36" emissive="#0a252d" :emissive-intensity=".4" :metalness=".7" :roughness=".22" />
    </TresMesh>
    <TresGroup ref="scanner" :position="[.08, .34, 0]">
      <TresMesh>
        <TresCylinderGeometry :args="[.085, .1, .065, 18]" />
        <TresMeshStandardMaterial color="#b9e9ef" :metalness=".68" />
      </TresMesh>
      <TresMesh :position="[.12, .02, 0]">
        <TresBoxGeometry :args="[.22, .018, .018]" />
        <TresMeshBasicMaterial color="#b7fbff" />
      </TresMesh>
    </TresGroup>
    <TresMesh ref="beacon" :position="[.28, .27, -.17]">
      <TresSphereGeometry :args="[0.055, 12, 8]" />
      <TresMeshBasicMaterial :color="active ? '#d7ff72' : '#fff1c4'" />
    </TresMesh>
    <TresPointLight :position="[.42, .08, 0]" :color="bodyColor" :intensity="3.5" :distance="2.4" />
    <TresMesh ref="faultRing" :position="[0, -.105, 0]" :rotation="[-Math.PI / 2, 0, 0]">
      <TresRingGeometry :args="[.44, .49, 28]" />
      <TresMeshBasicMaterial color="#ff405e" transparent :opacity="0" :depth-write="false" />
    </TresMesh>
    <TresMesh :position="[-0.29, -0.18, 0.31]" :rotation="[Math.PI / 2, 0, 0]">
      <TresCylinderGeometry :args="[0.105, 0.105, 0.07, 12]" />
      <TresMeshStandardMaterial color="#13262d" />
    </TresMesh>
    <TresMesh :position="[0.29, -0.18, 0.31]" :rotation="[Math.PI / 2, 0, 0]">
      <TresCylinderGeometry :args="[0.105, 0.105, 0.07, 12]" />
      <TresMeshStandardMaterial color="#13262d" />
    </TresMesh>
    <TresMesh :position="[-0.29, -0.18, -0.31]" :rotation="[Math.PI / 2, 0, 0]">
      <TresCylinderGeometry :args="[0.105, 0.105, 0.07, 12]" /><TresMeshStandardMaterial color="#13262d" />
    </TresMesh>
    <TresMesh :position="[0.29, -0.18, -0.31]" :rotation="[Math.PI / 2, 0, 0]">
      <TresCylinderGeometry :args="[0.105, 0.105, 0.07, 12]" /><TresMeshStandardMaterial color="#13262d" />
    </TresMesh>
  </TresGroup>
</template>
