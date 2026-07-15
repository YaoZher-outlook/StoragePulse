export type FrameDirection = -1 | 0 | 1

export interface FrameMomentumState {
  position: number
  target: number
  velocity: number
  direction: FrameDirection
  lastInputTime: number
  lastSampleTime: number
  coastStartTime: number
  coastOrigin: number
  coastDistance: number
  coastDurationMs: number
  coastConsumed: boolean
  coasting: boolean
}

export interface FrameMomentumConfig {
  releaseDelayMs: number
  activeInputWindowMs: number
  velocitySmoothing: number
  minimumSeedVelocity: number
  maximumVelocity: number
  minimumCoastFrames: number
  maximumCoastFrames: number
  minimumCoastDurationMs: number
  maximumCoastDurationMs: number
  coastDistancePerVelocity: number
  frictionCurve: number
  inputDeadZoneFrames: number
}

export const defaultFrameMomentumConfig: FrameMomentumConfig = {
  // Only a physical wheel event moves this clock. ScrollTrigger micro-updates
  // must never postpone release indefinitely.
  releaseDelayMs: 58,
  activeInputWindowMs: 58,
  velocitySmoothing: 0.58,
  minimumSeedVelocity: 30,
  maximumVelocity: 72,
  minimumCoastFrames: 4,
  maximumCoastFrames: 8,
  minimumCoastDurationMs: 310,
  maximumCoastDurationMs: 420,
  coastDistancePerVelocity: 0.12,
  frictionCurve: 4.25,
  inputDeadZoneFrames: 0.002,
}

export function clampFrame(value: number, frameCount: number) {
  const maximum = Math.max(0, frameCount - 1)
  return Math.max(0, Math.min(maximum, Number.isFinite(value) ? value : 0))
}

function directionOf(value: number): FrameDirection {
  if (value > 0) return 1
  if (value < 0) return -1
  return 0
}

function clamp(value: number, minimum: number, maximum: number) {
  return Math.max(minimum, Math.min(maximum, value))
}

export function createFrameMomentumState(position = 0): FrameMomentumState {
  return {
    position,
    target: position,
    velocity: 0,
    direction: 0,
    lastInputTime: 0,
    lastSampleTime: 0,
    coastStartTime: 0,
    coastOrigin: position,
    coastDistance: 0,
    coastDurationMs: 0,
    coastConsumed: false,
    coasting: false,
  }
}

/**
 * Register one real wheel event. This is deliberately separate from absolute
 * scroll progress: GSAP may emit many tiny progress updates after one wheel
 * event, but only another native wheel event is allowed to reset release time.
 */
export function registerFrameWheel(
  state: FrameMomentumState,
  timestamp: number,
  wheelDirection: number,
  deltaPixels: number,
  config: FrameMomentumConfig = defaultFrameMomentumConfig,
): FrameMomentumState {
  const direction = directionOf(wheelDirection)
  if (!direction) return state

  const energy = clamp(Math.abs(deltaPixels) / 240, 0, 1)
  const seededSpeed = config.minimumSeedVelocity
    + (config.maximumVelocity - config.minimumSeedVelocity) * energy
  const sameDirectionSpeed = state.direction === direction ? Math.abs(state.velocity) : 0
  const speed = clamp(Math.max(seededSpeed, sameDirectionSpeed), config.minimumSeedVelocity, config.maximumVelocity)

  return {
    ...state,
    velocity: direction * speed,
    direction,
    lastInputTime: timestamp,
    coastStartTime: 0,
    coastOrigin: state.position,
    coastDistance: 0,
    coastDurationMs: 0,
    coastConsumed: false,
    coasting: false,
  }
}

/**
 * Apply absolute ScrollTrigger progress as a delta. A coast lead is therefore
 * preserved instead of snapping back to the raw scroll frame. Progress samples
 * can refine speed while a real wheel gesture is active, but they never update
 * lastInputTime.
 */
export function applyFrameInput(
  state: FrameMomentumState,
  rawFrame: number,
  timestamp: number,
  frameCount: number,
  config: FrameMomentumConfig = defaultFrameMomentumConfig,
): FrameMomentumState {
  const target = clampFrame(rawFrame, frameCount)
  const delta = target - state.target
  if (Math.abs(delta) <= config.inputDeadZoneFrames) return { ...state, target }

  // Before the first native wheel event, programmatic navigation and scrollbar
  // input simply synchronize the sequence without inventing momentum.
  if (state.lastInputTime <= 0) {
    return {
      ...createFrameMomentumState(target),
      target,
      lastSampleTime: timestamp,
    }
  }

  const wheelActive = timestamp - state.lastInputTime <= config.activeInputWindowMs
  const deltaDirection = directionOf(delta)
  const elapsed = state.lastSampleTime > 0
    ? clamp((timestamp - state.lastSampleTime) / 1_000, 1 / 240, 0.12)
    : 1 / 60

  let velocity = state.velocity
  if (wheelActive && deltaDirection === state.direction) {
    const sampledSpeed = clamp(Math.abs(delta / elapsed), 0, config.maximumVelocity)
    const speed = Math.abs(state.velocity) * (1 - config.velocitySmoothing)
      + sampledSpeed * config.velocitySmoothing
    velocity = state.direction * clamp(speed, config.minimumSeedVelocity, config.maximumVelocity)
  }

  // Tiny post-wheel ScrollTrigger updates are allowed to update the raw target,
  // but once coast starts they cannot perturb its deterministic trajectory.
  const shouldTrackRaw = !state.coasting || wheelActive
  const position = shouldTrackRaw
    ? clampFrame(state.position + delta, frameCount)
    : state.position

  return {
    ...state,
    position,
    target,
    velocity,
    lastSampleTime: timestamp,
    coasting: wheelActive ? false : state.coasting,
    coastStartTime: wheelActive ? 0 : state.coastStartTime,
  }
}

function beginCoast(
  state: FrameMomentumState,
  timestamp: number,
  frameCount: number,
  config: FrameMomentumConfig,
): FrameMomentumState {
  const direction = state.direction || directionOf(state.velocity)
  if (!direction) return { ...state, velocity: 0, coastConsumed: true, coasting: false }

  const available = direction > 0
    ? Math.max(0, frameCount - 1 - state.position)
    : Math.max(0, state.position)
  const requestedDistance = clamp(
    Math.abs(state.velocity) * config.coastDistancePerVelocity,
    config.minimumCoastFrames,
    config.maximumCoastFrames,
  )
  const coastDistance = Math.min(available, requestedDistance)
  if (coastDistance <= config.inputDeadZoneFrames) {
    return { ...state, velocity: 0, coastConsumed: true, coasting: false }
  }

  const distanceRatio = (coastDistance - config.minimumCoastFrames)
    / Math.max(1, config.maximumCoastFrames - config.minimumCoastFrames)
  const coastDurationMs = config.minimumCoastDurationMs
    + clamp(distanceRatio, 0, 1) * (config.maximumCoastDurationMs - config.minimumCoastDurationMs)

  return {
    ...state,
    coasting: true,
    coastStartTime: timestamp,
    coastOrigin: state.position,
    coastDistance,
    coastDurationMs,
  }
}

/** Advance a one-direction release coast using an exponential friction curve. */
export function advanceFrameMomentum(
  state: FrameMomentumState,
  timestamp: number,
  frameCount: number,
  config: FrameMomentumConfig = defaultFrameMomentumConfig,
): FrameMomentumState {
  if (state.lastInputTime <= 0) return state
  if (!state.coasting) {
    if (state.coastConsumed) return state
    if (timestamp - state.lastInputTime < config.releaseDelayMs) return state
    return beginCoast(state, timestamp, frameCount, config)
  }

  const elapsedMs = Math.max(0, timestamp - state.coastStartTime)
  const progress = clamp(elapsedMs / Math.max(1, state.coastDurationMs), 0, 1)
  const denominator = 1 - Math.exp(-config.frictionCurve)
  const frictionProgress = denominator > 0
    ? (1 - Math.exp(-config.frictionCurve * progress)) / denominator
    : progress
  const position = clampFrame(
    state.coastOrigin + state.direction * state.coastDistance * frictionProgress,
    frameCount,
  )

  if (progress >= 1) {
    return {
      ...state,
      position,
      velocity: 0,
      coastConsumed: true,
      coasting: false,
    }
  }

  const seconds = Math.max(0.001, state.coastDurationMs / 1_000)
  const velocityMagnitude = state.coastDistance * config.frictionCurve
    * Math.exp(-config.frictionCurve * progress) / (seconds * denominator)
  return {
    ...state,
    position,
    velocity: state.direction * velocityMagnitude,
  }
}

export function shouldAnimateFrameMomentum(
  state: FrameMomentumState,
  timestamp: number,
  config: FrameMomentumConfig = defaultFrameMomentumConfig,
) {
  if (state.lastInputTime <= 0) return false
  return state.coasting || (!state.coastConsumed && timestamp - state.lastInputTime <= config.releaseDelayMs)
}
