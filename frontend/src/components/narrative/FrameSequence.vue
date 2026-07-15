<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import {
  advanceInertialProgress,
  clampProgress,
  injectScrollVelocity,
  isInertialProgressSettled,
  type InertialProgressState,
} from '@/utils/inertialProgress'

const props = withDefaults(defineProps<{
  baseUrl?: string
  frameCount?: number
  showCapture?: boolean
}>(), { baseUrl: '', frameCount: 48, showCapture: false })

const canvas = ref<HTMLCanvasElement>()
const currentFrame = ref(0)
const targetFrame = ref(0)
const loadProgress = ref(0)
const isGliding = ref(false)
const frames = new Map<number, HTMLImageElement>()
const requestedFrames = new Set<number>()
let resizeObserver: ResizeObserver | undefined
let reducedMotionQuery: MediaQueryList | undefined
let motionPreferenceListener: (() => void) | undefined
let pendingFrames: number[] = []
let activeLoads = 0
let settledLoads = 0
let animationFrame = 0
let lastAnimationTime = 0
let lastInputTime = 0
let lastInputTarget = 0
let reduceMotion = false
let motion: InertialProgressState = { current: 0, target: 0, velocity: 0 }

function frameUrl(index: number) {
  return `${props.baseUrl}${String(index + 1).padStart(4, '0')}.webp`
}

function resize() {
  const el = canvas.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  const dpr = Math.min(window.devicePixelRatio || 1, 1.6)
  el.width = Math.max(1, Math.floor(rect.width * dpr))
  el.height = Math.max(1, Math.floor(rect.height * dpr))
  drawProgress(motion.current)
}

function drawProcedural(context: CanvasRenderingContext2D, width: number, height: number, progress: number) {
  const gradient = context.createLinearGradient(0, 0, width, height)
  gradient.addColorStop(0, '#041117')
  gradient.addColorStop(.58, '#0a2831')
  gradient.addColorStop(1, progress > .62 ? '#351f18' : '#08202a')
  context.fillStyle = gradient
  context.fillRect(0, 0, width, height)

  const horizon = height * (.42 - progress * .08)
  context.strokeStyle = 'rgba(72, 218, 239, .13)'
  context.lineWidth = 1
  for (let i = -8; i <= 8; i += 1) {
    context.beginPath()
    context.moveTo(width / 2, horizon)
    context.lineTo(width / 2 + i * width * .16, height)
    context.stroke()
  }
  for (let i = 0; i < 8; i += 1) {
    const y = horizon + (i / 8) ** 1.75 * (height - horizon)
    context.beginPath(); context.moveTo(0, y); context.lineTo(width, y); context.stroke()
  }

  const offset = (progress * width * .42) % (width * .18)
  for (let side = 0; side < 2; side += 1) {
    for (let row = 0; row < 6; row += 1) {
      const depth = row / 6
      const boxW = width * (.17 - depth * .08)
      const boxH = height * (.32 - depth * .13)
      const x = side === 0 ? -offset + row * width * .18 - boxW * .5 : width + offset - (row + 1) * width * .18
      const y = horizon - boxH * .28
      context.fillStyle = side === 0 ? `rgba(16, 118, 136, ${.7 - depth * .32})` : `rgba(214, 104, 51, ${.62 - depth * .28})`
      context.fillRect(x, y, boxW, boxH)
      context.strokeStyle = 'rgba(255,255,255,.42)'
      for (let level = 1; level < 4; level += 1) {
        context.beginPath(); context.moveTo(x, y + boxH * level / 4); context.lineTo(x + boxW, y + boxH * level / 4); context.stroke()
      }
    }
  }

  const agvX = width * (.2 + progress * .65)
  const agvY = height * (.75 - Math.sin(progress * Math.PI) * .05)
  context.save()
  context.translate(agvX, agvY)
  context.fillStyle = '#0ebfdc'; context.fillRect(-42, -15, 84, 30)
  context.fillStyle = '#d9ff73'; context.beginPath(); context.arc(24, -18, 6, 0, Math.PI * 2); context.fill()
  context.fillStyle = '#11262d'; context.fillRect(-32, 13, 16, 7); context.fillRect(17, 13, 16, 7)
  context.restore()

  const glow = context.createRadialGradient(agvX, agvY, 2, agvX, agvY, width * .18)
  glow.addColorStop(0, 'rgba(35,220,245,.22)')
  glow.addColorStop(1, 'rgba(35,220,245,0)')
  context.fillStyle = glow
  context.fillRect(agvX - width * .2, agvY - width * .2, width * .4, width * .4)

  context.fillStyle = '#b8eaf1'
  context.font = `700 ${Math.max(11, width * .014)}px Inter, sans-serif`
  context.letterSpacing = '0.16em'
  context.fillText(`FRAME ${String(Math.round(progress * (props.frameCount - 1)) + 1).padStart(4, '0')}`, 28, 38)
}

function drawImageCover(context: CanvasRenderingContext2D, image: HTMLImageElement, alpha = 1) {
  const el = canvas.value
  if (!el || !image.complete || !image.naturalWidth) return
  const scale = Math.max(el.width / image.naturalWidth, el.height / image.naturalHeight)
  const width = image.naturalWidth * scale
  const height = image.naturalHeight * scale
  context.save()
  context.globalAlpha = alpha
  context.drawImage(image, (el.width - width) / 2, (el.height - height) / 2, width, height)
  context.restore()
}

function drawProgress(progress: number) {
  const normalized = clampProgress(progress)
  const framePosition = normalized * Math.max(1, props.frameCount - 1)
  const lowerFrame = Math.floor(framePosition)
  const upperFrame = Math.min(props.frameCount - 1, lowerFrame + 1)
  const blend = framePosition - lowerFrame
  currentFrame.value = Math.round(framePosition)
  const el = canvas.value
  const context = el?.getContext('2d')
  if (!el || !context) return
  context.clearRect(0, 0, el.width, el.height)
  const lowerImage = frames.get(lowerFrame)
  const upperImage = frames.get(upperFrame)
  if (lowerImage?.complete && lowerImage.naturalWidth) {
    drawImageCover(context, lowerImage)
    // Cross-fading adjacent WebP frames removes the visible 48-step cadence.
    if (upperFrame !== lowerFrame && upperImage?.complete && upperImage.naturalWidth && blend > .015) {
      const easedBlend = blend * blend * (3 - 2 * blend)
      drawImageCover(context, upperImage, easedBlend)
    }
  } else if (upperImage?.complete && upperImage.naturalWidth) {
    drawImageCover(context, upperImage)
  } else {
    drawProcedural(context, el.width, el.height, normalized)
  }
}

function ensureAnimation() {
  if (!animationFrame) animationFrame = window.requestAnimationFrame(animate)
}

function animate(timestamp: number) {
  animationFrame = 0
  const elapsed = lastAnimationTime ? (timestamp - lastAnimationTime) / 1_000 : 1 / 60
  lastAnimationTime = timestamp
  motion = advanceInertialProgress(motion, elapsed)
  drawProgress(motion.current)
  isGliding.value = !isInertialProgressSettled(motion)
  if (isGliding.value) ensureAnimation()
  else lastAnimationTime = 0
}

function prioritizeFrame(index: number) {
  const priorities = [index, index + 1, index - 1, index + 2, index - 2]
    .filter((value) => value >= 0 && value < props.frameCount && !requestedFrames.has(value))
  priorities.reverse().forEach((value) => {
    const queuedIndex = pendingFrames.indexOf(value)
    if (queuedIndex >= 0) pendingFrames.splice(queuedIndex, 1)
    pendingFrames.unshift(value)
  })
  pumpPreloadQueue()
}

function setProgress(progress: number, options: { immediate?: boolean } = {}) {
  const target = clampProgress(progress)
  const now = performance.now()
  const elapsed = lastInputTime ? (now - lastInputTime) / 1_000 : 1 / 60
  if (!options.immediate && !reduceMotion && lastInputTime) {
    motion.velocity = injectScrollVelocity(motion.velocity, target - lastInputTarget, elapsed)
  }
  motion.target = target
  targetFrame.value = Math.round(target * Math.max(1, props.frameCount - 1))
  lastInputTime = now
  lastInputTarget = target
  prioritizeFrame(targetFrame.value)
  if (options.immediate || reduceMotion) {
    motion = { current: target, target, velocity: 0 }
    isGliding.value = false
    drawProgress(target)
    return
  }
  isGliding.value = true
  ensureAnimation()
}

function preload() {
  if (!props.baseUrl) { loadProgress.value = 1; return }
  // First frames are most likely to be needed; the queue can be reprioritized while scrolling.
  pendingFrames = Array.from({ length: props.frameCount }, (_, index) => index)
  pumpPreloadQueue()
}

function pumpPreloadQueue() {
  if (!props.baseUrl) return
  while (activeLoads < 6 && pendingFrames.length) {
    const index = pendingFrames.shift()
    if (index === undefined || requestedFrames.has(index)) continue
    requestedFrames.add(index)
    activeLoads += 1
    const image = new Image()
    image.decoding = 'async'
    image.fetchPriority = index < 8 ? 'high' : 'auto'
    const settle = (loaded: boolean) => {
      if (loaded) frames.set(index, image)
      activeLoads -= 1
      settledLoads += 1
      loadProgress.value = settledLoads / props.frameCount
      if (Math.abs(index - currentFrame.value) <= 1) drawProgress(motion.current)
      pumpPreloadQueue()
    }
    image.onload = () => settle(true)
    image.onerror = () => settle(false)
    image.src = frameUrl(index)
  }
}

function captureCurrentFrame() {
  canvas.value?.toBlob((blob) => {
    if (!blob) return
    const anchor = document.createElement('a')
    anchor.href = URL.createObjectURL(blob)
    anchor.download = `storagepulse-frame-${String(currentFrame.value + 1).padStart(4, '0')}.png`
    anchor.click()
    URL.revokeObjectURL(anchor.href)
  }, 'image/png')
}

onMounted(async () => {
  await nextTick()
  reducedMotionQuery = window.matchMedia('(prefers-reduced-motion: reduce)')
  motionPreferenceListener = () => {
    reduceMotion = reducedMotionQuery?.matches ?? false
    if (reduceMotion) setProgress(motion.target, { immediate: true })
  }
  reducedMotionQuery.addEventListener('change', motionPreferenceListener)
  motionPreferenceListener()
  resizeObserver = new ResizeObserver(resize)
  if (canvas.value) resizeObserver.observe(canvas.value)
  preload()
  resize()
})
onBeforeUnmount(() => {
  resizeObserver?.disconnect()
  if (animationFrame) window.cancelAnimationFrame(animationFrame)
  if (motionPreferenceListener) reducedMotionQuery?.removeEventListener('change', motionPreferenceListener)
})

defineExpose({ setProgress, captureCurrentFrame, currentFrame })
</script>

<template>
  <div
    class="frame-sequence"
    :data-frame="currentFrame"
    :data-target-frame="targetFrame"
    :data-gliding="isGliding"
  >
    <canvas ref="canvas" aria-label="滚动驱动的仓储帧序列" />
    <div class="frame-sequence__hud">
      <span>{{ String(currentFrame + 1).padStart(3, '0') }} / {{ frameCount }}</span>
      <div class="frame-sequence__timeline">
        <i :style="{ width: `${currentFrame / Math.max(1, frameCount - 1) * 100}%` }" />
        <b :style="{ left: `${targetFrame / Math.max(1, frameCount - 1) * 100}%` }" />
      </div>
      <span class="frame-sequence__loaded">ASSETS {{ Math.round(loadProgress * 100) }}%</span>
      <span class="frame-sequence__motion" :class="{ active: isGliding }"><i />{{ isGliding ? 'COASTING' : 'INERTIA' }}</span>
      <button v-if="showCapture" type="button" @click="captureCurrentFrame">CAPTURE FRAME</button>
    </div>
  </div>
</template>

<style scoped>
.frame-sequence { position: relative; width: 100%; height: 100%; min-height: 440px; overflow: hidden; border-radius: inherit; background: #061820; }
canvas { display: block; width: 100%; height: 100%; }
.frame-sequence__hud { position: absolute; inset: auto 18px 18px; display: flex; align-items: center; gap: 10px; color: #b8eaf1; font: 700 8px/1 var(--font-display); letter-spacing: .14em; }
.frame-sequence__timeline { position: relative; width: 94px; height: 2px; background: rgba(118,224,241,.18); }
.frame-sequence__timeline > i { display: block; height: 100%; background: #55dff1; box-shadow: 0 0 8px rgba(85,223,241,.5); transition: width .04s linear; }
.frame-sequence__timeline > b { position: absolute; top: -3px; width: 1px; height: 8px; background: #ff9a52; box-shadow: 0 0 7px #ff9a52; transform: translateX(-50%); transition: left .04s linear; }
.frame-sequence__loaded { color: #52757f; font-size: 6px; }
.frame-sequence__motion { display: inline-flex; align-items: center; gap: 6px; margin-left: 3px; color: #5f8690; transition: color .2s ease; }
.frame-sequence__motion > i { width: 5px; height: 5px; border-radius: 50%; background: #3b7784; transition: .2s ease; }
.frame-sequence__motion.active { color: #a8eff8; }
.frame-sequence__motion.active > i { background: #62e4f4; box-shadow: 0 0 8px #62e4f4; }
.frame-sequence__hud button { margin-left: auto; padding: 7px 9px; color: #b8eaf1; border: 1px solid rgba(93,218,239,.24); border-radius: 6px; background: rgba(4,20,27,.62); font: inherit; letter-spacing: .08em; cursor: pointer; }
</style>
