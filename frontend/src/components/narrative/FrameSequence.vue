<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref } from 'vue'
import {
  advanceFrameMomentum,
  applyFrameInput,
  clampFrame,
  createFrameMomentumState,
  defaultFrameMomentumConfig,
  registerFrameWheel,
  shouldAnimateFrameMomentum,
  type FrameMomentumState,
} from '@/utils/frameMomentum'

const props = withDefaults(defineProps<{
  baseUrl?: string
  frameCount?: number
  showCapture?: boolean
  externalMomentum?: boolean
}>(), { baseUrl: '', frameCount: 48, showCapture: false, externalMomentum: false })

interface CachedBitmap {
  bitmap: ImageBitmap
  touchedAt: number
}

const MAX_BITMAP_CACHE = 20
const MAX_CONCURRENT_LOADS = 6
const MAX_BLOB_PREFETCH = 3
const host = ref<HTMLElement>()
const canvas = ref<HTMLCanvasElement>()
const currentFrame = ref(0)
const targetFrame = ref(0)
const positionFrame = ref(0)
const cacheSize = ref(0)
const isGliding = ref(false)
const motionPhase = ref<'READY' | 'TRACKING' | 'COASTING'>('READY')
const bitmapCache = new Map<number, CachedBitmap>()
const blobCache = new Map<number, Blob>()
const blobRequests = new Map<number, Promise<Blob>>()
const loadingFrames = new Set<number>()
let pendingFrames: number[] = []
let activeLoads = 0
let activeBlobPrefetches = 0
let blobPrefetchQueue: number[] = []
let disposed = false
let cacheClock = 0
let lastDrawnFrame = -1
let desiredFrame = 0
let animationFrame = 0
let resizeObserver: ResizeObserver | undefined
let reducedMotionQuery: MediaQueryList | undefined
let motionPreferenceListener: (() => void) | undefined
let visibilityListener: (() => void) | undefined
let reduceMotion = false
let motion: FrameMomentumState = createFrameMomentumState(0)
let externalLastWheelTime = 0
let externalDirection: -1 | 0 | 1 = 0
let externalSettleTimer = 0

function frameUrl(index: number) {
  return `${props.baseUrl}${String(index + 1).padStart(4, '0')}.webp`
}

function frameIndex(value: number) {
  return Math.round(clampFrame(value, props.frameCount))
}

function drawFallback() {
  const el = canvas.value
  const context = el?.getContext('2d')
  if (!el || !context) return
  const gradient = context.createLinearGradient(0, 0, el.width, el.height)
  gradient.addColorStop(0, '#020a0f')
  gradient.addColorStop(0.58, '#08212a')
  gradient.addColorStop(1, '#0d3039')
  context.fillStyle = gradient
  context.fillRect(0, 0, el.width, el.height)
  context.strokeStyle = 'rgba(80, 224, 242, .12)'
  context.lineWidth = 1
  for (let x = 0; x <= el.width; x += Math.max(42, el.width / 18)) {
    context.beginPath(); context.moveTo(x, 0); context.lineTo(x, el.height); context.stroke()
  }
  for (let y = 0; y <= el.height; y += Math.max(42, el.height / 11)) {
    context.beginPath(); context.moveTo(0, y); context.lineTo(el.width, y); context.stroke()
  }
}

function drawBitmapCover(bitmap: ImageBitmap) {
  const el = canvas.value
  const context = el?.getContext('2d')
  if (!el || !context) return
  const scale = Math.max(el.width / bitmap.width, el.height / bitmap.height)
  const width = bitmap.width * scale
  const height = bitmap.height * scale
  context.clearRect(0, 0, el.width, el.height)
  context.globalAlpha = 1
  context.imageSmoothingEnabled = true
  context.imageSmoothingQuality = 'medium'
  // Exactly one real frame is drawn. There is no adjacent-frame blend.
  context.drawImage(bitmap, (el.width - width) / 2, (el.height - height) / 2, width, height)
}

function renderFrame(index: number, force = false) {
  const normalized = frameIndex(index)
  desiredFrame = normalized
  const cached = bitmapCache.get(normalized)
  if (!cached) {
    prioritizeFrames(normalized, motion.direction || 1)
    return
  }
  cached.touchedAt = ++cacheClock
  if (!force && lastDrawnFrame === normalized) return
  drawBitmapCover(cached.bitmap)
  lastDrawnFrame = normalized
  currentFrame.value = normalized
}

function resize() {
  const el = canvas.value
  if (!el) return
  const rect = el.getBoundingClientRect()
  const dpr = Math.min(window.devicePixelRatio || 1, 1.15)
  el.width = Math.min(1600, Math.max(1, Math.floor(rect.width * dpr)))
  el.height = Math.min(900, Math.max(1, Math.floor(rect.height * dpr)))
  lastDrawnFrame = -1
  if (bitmapCache.has(currentFrame.value)) renderFrame(currentFrame.value, true)
  else drawFallback()
}

function evictBitmaps() {
  if (bitmapCache.size <= MAX_BITMAP_CACHE) return
  const protectedFrames = new Set<number>()
  for (let distance = -3; distance <= 3; distance += 1) {
    protectedFrames.add(frameIndex(desiredFrame + distance))
  }
  for (let distance = 1; distance <= 9; distance += 1) {
    protectedFrames.add(frameIndex(desiredFrame + (motion.direction || 1) * distance))
  }
  const candidates = [...bitmapCache.entries()]
    .filter(([index]) => !protectedFrames.has(index))
    .sort((left, right) => left[1].touchedAt - right[1].touchedAt)
  while (bitmapCache.size > MAX_BITMAP_CACHE && candidates.length) {
    const [index, cached] = candidates.shift()!
    cached.bitmap.close()
    bitmapCache.delete(index)
  }
  cacheSize.value = bitmapCache.size
}

function prioritizeFrames(center: number, direction: number) {
  if (!props.baseUrl) return
  const normalizedDirection = direction < 0 ? -1 : 1
  const order = [center]
  // Keep the entire 4-8 frame coast pre-decoded, with a small safety margin.
  for (let distance = 1; distance <= 10; distance += 1) order.push(center + normalizedDirection * distance)
  for (let distance = 1; distance <= 6; distance += 1) order.push(center - normalizedDirection * distance)
  const valid = order
    .map(frameIndex)
    .filter((index, position, values) => values.indexOf(index) === position)
    .filter((index) => !bitmapCache.has(index) && !loadingFrames.has(index))
  pendingFrames = [...valid, ...pendingFrames.filter((index) => !valid.includes(index))]
  pumpLoadQueue()
}

function requestFrameBlob(index: number) {
  const cached = blobCache.get(index)
  if (cached) return Promise.resolve(cached)
  const pending = blobRequests.get(index)
  if (pending) return pending

  const request = fetch(frameUrl(index), { cache: 'force-cache' })
    .then((response) => {
      if (!response.ok) throw new Error(`Frame ${index + 1} returned ${response.status}`)
      return response.blob()
    })
    .then((blob) => {
      if (!disposed) blobCache.set(index, blob)
      return blob
    })
    .finally(() => blobRequests.delete(index))
  blobRequests.set(index, request)
  return request
}

function pumpBlobPrefetch() {
  while (!disposed && activeBlobPrefetches < MAX_BLOB_PREFETCH && blobPrefetchQueue.length) {
    const index = blobPrefetchQueue.shift()
    if (index === undefined || blobCache.has(index)) continue
    activeBlobPrefetches += 1
    void requestFrameBlob(index)
      .catch(() => undefined)
      .finally(() => {
        activeBlobPrefetches -= 1
        pumpBlobPrefetch()
      })
  }
}

function prefetchCompressedFrames() {
  if (!props.baseUrl) return
  // All 48 compressed WebPs are only a few megabytes. Keeping those blobs hot
  // removes network stalls while the LRU below limits expensive decoded memory.
  blobPrefetchQueue = Array.from({ length: props.frameCount }, (_, index) => index)
  pumpBlobPrefetch()
}

function pumpLoadQueue() {
  while (activeLoads < MAX_CONCURRENT_LOADS && pendingFrames.length) {
    const index = pendingFrames.shift()
    if (index === undefined || loadingFrames.has(index) || bitmapCache.has(index)) continue
    activeLoads += 1
    loadingFrames.add(index)
    void requestFrameBlob(index)
      .then((blob) => createImageBitmap(blob))
      .then((bitmap) => {
        if (disposed) { bitmap.close(); return }
        bitmapCache.set(index, { bitmap, touchedAt: ++cacheClock })
        cacheSize.value = bitmapCache.size
        evictBitmaps()
        if (index === desiredFrame) renderFrame(index, true)
      })
      .catch(() => undefined)
      .finally(() => {
        activeLoads -= 1
        loadingFrames.delete(index)
        pumpLoadQueue()
      })
  }
}

function isSequenceVisibleForWheel() {
  const element = host.value
  if (!element) return false
  const rect = element.getBoundingClientRect()
  if (rect.bottom <= 0 || rect.top >= window.innerHeight || rect.right <= 0 || rect.left >= window.innerWidth) return false

  // IntersectionObserver ignores opacity. The sequence is cross-faded out by
  // its parent when the live 3D stage takes over, so inspect nearby ancestors.
  let ancestor: HTMLElement | null = element
  for (let depth = 0; ancestor && depth < 4; depth += 1, ancestor = ancestor.parentElement) {
    const style = window.getComputedStyle(ancestor)
    if (style.display === 'none' || style.visibility === 'hidden' || Number.parseFloat(style.opacity || '1') < 0.08) return false
  }
  return true
}

function wheelPixels(event: WheelEvent) {
  let delta = Math.abs(event.deltaY) >= Math.abs(event.deltaX) ? event.deltaY : event.deltaX
  if (event.deltaMode === WheelEvent.DOM_DELTA_LINE) delta *= 16
  else if (event.deltaMode === WheelEvent.DOM_DELTA_PAGE) delta *= window.innerHeight
  return delta
}

function handleWheel(event: WheelEvent) {
  if (reduceMotion || !isSequenceVisibleForWheel()) return
  const delta = wheelPixels(event)
  if (Math.abs(delta) < 0.5) return

  // This timestamp is the release authority. setProgress() may still receive
  // GSAP micro-updates, but none of them can postpone the coast.
  const now = performance.now()
  if (props.externalMomentum) {
    externalLastWheelTime = now
    externalDirection = Math.sign(delta) as -1 | 1
    isGliding.value = false
    motionPhase.value = 'TRACKING'
    return
  }
  motion = registerFrameWheel(motion, now, Math.sign(delta), Math.abs(delta))
  positionFrame.value = motion.position
  isGliding.value = false
  motionPhase.value = 'TRACKING'
  prioritizeFrames(frameIndex(motion.position), motion.direction || 1)
  ensureAnimation()
}

function ensureAnimation() {
  if (!animationFrame && !document.hidden) animationFrame = window.requestAnimationFrame(animate)
}

function animate(timestamp: number) {
  animationFrame = 0
  motion = advanceFrameMomentum(motion, timestamp, props.frameCount)
  positionFrame.value = motion.position
  renderFrame(motion.position)
  isGliding.value = motion.coasting
  motionPhase.value = motion.coasting
    ? 'COASTING'
    : timestamp - motion.lastInputTime < defaultFrameMomentumConfig.releaseDelayMs ? 'TRACKING' : 'READY'
  if (shouldAnimateFrameMomentum(motion, timestamp)) ensureAnimation()
  else {
    isGliding.value = false
    motionPhase.value = 'READY'
  }
}

function setProgress(progress: number, options: { immediate?: boolean } = {}) {
  const target = clampFrame(progress * Math.max(1, props.frameCount - 1), props.frameCount)
  targetFrame.value = frameIndex(target)
  if (options.immediate || reduceMotion) {
    motion = createFrameMomentumState(target)
    positionFrame.value = target
    isGliding.value = false
    motionPhase.value = 'READY'
    renderFrame(target)
    return
  }

  if (props.externalMomentum) {
    const previous = motion.position
    const delta = target - previous
    const direction = Math.sign(delta) as -1 | 0 | 1
    const now = performance.now()
    const moving = Math.abs(delta) > defaultFrameMomentumConfig.inputDeadZoneFrames
    const released = externalLastWheelTime > 0
      && now - externalLastWheelTime >= defaultFrameMomentumConfig.releaseDelayMs
    motion = {
      ...createFrameMomentumState(target),
      target,
      direction: direction || externalDirection,
      lastInputTime: externalLastWheelTime,
      lastSampleTime: now,
    }
    positionFrame.value = target
    isGliding.value = moving && released
    motionPhase.value = moving ? (isGliding.value ? 'COASTING' : 'TRACKING') : motionPhase.value
    renderFrame(target)
    prioritizeFrames(frameIndex(target), direction || externalDirection || 1)
    window.clearTimeout(externalSettleTimer)
    externalSettleTimer = window.setTimeout(() => {
      isGliding.value = false
      motionPhase.value = 'READY'
      externalDirection = 0
    }, 110)
    return
  }

  motion = applyFrameInput(motion, target, performance.now(), props.frameCount)
  positionFrame.value = motion.position
  isGliding.value = motion.coasting
  motionPhase.value = motion.coasting ? 'COASTING' : 'TRACKING'
  renderFrame(motion.position)
  prioritizeFrames(frameIndex(motion.position), motion.direction || Math.sign(motion.velocity) || 1)
  ensureAnimation()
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
  disposed = false
  await nextTick()
  reducedMotionQuery = window.matchMedia('(prefers-reduced-motion: reduce)')
  motionPreferenceListener = () => {
    reduceMotion = reducedMotionQuery?.matches ?? false
    if (reduceMotion) setProgress(motion.target / Math.max(1, props.frameCount - 1), { immediate: true })
  }
  reducedMotionQuery.addEventListener('change', motionPreferenceListener)
  motionPreferenceListener()
  visibilityListener = () => {
    if (document.hidden) {
      if (animationFrame) window.cancelAnimationFrame(animationFrame)
      animationFrame = 0
      motion = { ...motion, velocity: 0, coasting: false }
      isGliding.value = false
      motionPhase.value = 'READY'
    } else {
      renderFrame(currentFrame.value, true)
    }
  }
  document.addEventListener('visibilitychange', visibilityListener)
  window.addEventListener('wheel', handleWheel, { passive: true })
  resizeObserver = new ResizeObserver(resize)
  if (canvas.value) resizeObserver.observe(canvas.value)
  resize()
  prioritizeFrames(0, 1)
  prefetchCompressedFrames()
})

onBeforeUnmount(() => {
  disposed = true
  resizeObserver?.disconnect()
  if (animationFrame) window.cancelAnimationFrame(animationFrame)
  if (motionPreferenceListener) reducedMotionQuery?.removeEventListener('change', motionPreferenceListener)
  if (visibilityListener) document.removeEventListener('visibilitychange', visibilityListener)
  window.removeEventListener('wheel', handleWheel)
  window.clearTimeout(externalSettleTimer)
  bitmapCache.forEach(({ bitmap }) => bitmap.close())
  bitmapCache.clear()
  blobCache.clear()
  blobPrefetchQueue = []
})

defineExpose({ setProgress, captureCurrentFrame, currentFrame })
</script>

<template>
  <div
    ref="host"
    class="frame-sequence"
    :data-frame="currentFrame"
    :data-target-frame="targetFrame"
    :data-position="positionFrame.toFixed(3)"
    :data-gliding="isGliding"
    :data-cache-size="cacheSize"
    :data-release-time="motion.lastInputTime.toFixed(1)"
    :data-coast-origin="motion.coastOrigin.toFixed(3)"
    :data-coast-distance="motion.coastDistance.toFixed(3)"
    :data-momentum-source="externalMomentum ? 'smooth-scroll' : 'component'"
    data-render-mode="discrete"
  >
    <canvas ref="canvas" aria-label="滚动驱动的智慧仓储离散帧序列" />
    <div class="frame-sequence__hud">
      <span class="frame-sequence__count">{{ String(currentFrame + 1).padStart(3, '0') }} <i>/</i> {{ frameCount }}</span>
      <div class="frame-sequence__timeline" aria-hidden="true">
        <i :style="{ width: `${currentFrame / Math.max(1, frameCount - 1) * 100}%` }" />
        <b :style="{ left: `${targetFrame / Math.max(1, frameCount - 1) * 100}%` }" />
      </div>
      <span class="frame-sequence__cache">LRU {{ String(cacheSize).padStart(2, '0') }}/{{ MAX_BITMAP_CACHE }}</span>
      <span class="frame-sequence__motion" :class="{ active: isGliding }"><i />{{ motionPhase }}</span>
      <button v-if="showCapture" type="button" @click="captureCurrentFrame">CAPTURE</button>
    </div>
  </div>
</template>

<style scoped>
.frame-sequence { position: relative; width: 100%; height: 100%; min-height: 440px; overflow: hidden; background: #041117; }
canvas { display: block; width: 100%; height: 100%; }
.frame-sequence__hud { position: absolute; bottom: 20px; left: 50%; display: flex; align-items: center; gap: 13px; width: min(620px, calc(100vw - 48px)); padding: 11px 14px; border: 1px solid rgba(103,216,234,.12); border-radius: 4px; color: #d7f7fb; background: rgba(2,14,19,.66); box-shadow: 0 16px 40px rgba(0,0,0,.18); backdrop-filter: blur(12px); font: 700 10px/1 var(--font-display); letter-spacing: .13em; pointer-events: none; transform: translateX(-50%); }
.frame-sequence__count { min-width: 72px; }.frame-sequence__count i { color: #486b75; font-style: normal; }
.frame-sequence__timeline { position: relative; width: min(190px, 24vw); height: 2px; overflow: visible; background: rgba(118,224,241,.2); }
.frame-sequence__timeline > i { display: block; height: 100%; background: #62e4f4; box-shadow: 0 0 10px rgba(98,228,244,.55); }
.frame-sequence__timeline > b { position: absolute; top: -3px; width: 1px; height: 8px; background: #ff9a52; transform: translateX(-50%); }
.frame-sequence__cache { color: #64838b; font-size: 8px; }
.frame-sequence__motion { display: inline-flex; align-items: center; gap: 7px; margin-left: auto; color: #67868f; font-size: 8px; }
.frame-sequence__motion > i { width: 6px; height: 6px; border-radius: 50%; background: #416c76; }
.frame-sequence__motion.active { color: #c8f9ff; }.frame-sequence__motion.active > i { background: #70ecfa; box-shadow: 0 0 9px #70ecfa; }
.frame-sequence__hud button { padding: 7px 9px; color: #b8eaf1; border: 1px solid rgba(93,218,239,.24); border-radius: 4px; background: rgba(4,20,27,.62); font: inherit; pointer-events: auto; cursor: pointer; }
@media (max-width: 680px) { .frame-sequence__hud { bottom: 12px; width: calc(100vw - 30px); padding: 9px 11px; }.frame-sequence__cache { display: none; }.frame-sequence__timeline { width: 90px; } }
</style>
