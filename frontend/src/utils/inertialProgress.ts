export interface InertialProgressState {
  current: number
  target: number
  velocity: number
}

export interface InertialProgressConfig {
  stiffness: number
  damping: number
  maxVelocity: number
  settleDistance: number
  settleVelocity: number
}

export const defaultInertialProgressConfig: InertialProgressConfig = {
  stiffness: 48,
  damping: 9.6,
  maxVelocity: 1.05,
  settleDistance: 0.00016,
  settleVelocity: 0.0008,
}

export function clampProgress(value: number) {
  return Math.max(0, Math.min(1, Number.isFinite(value) ? value : 0))
}

export function advanceInertialProgress(
  state: InertialProgressState,
  elapsedSeconds: number,
  config: InertialProgressConfig = defaultInertialProgressConfig,
): InertialProgressState {
  // Clamp long/background-tab frames so a resumed page cannot jump dozens of frames.
  const dt = Math.max(1 / 240, Math.min(1 / 20, elapsedSeconds || 0))
  const displacement = state.target - state.current
  const acceleration = displacement * config.stiffness
  const dampedVelocity = (state.velocity + acceleration * dt) * Math.exp(-config.damping * dt)
  let velocity = Math.max(-config.maxVelocity, Math.min(config.maxVelocity, dampedVelocity))
  let current = state.current + velocity * dt

  if (current <= 0 && velocity < 0) { current = 0; velocity = 0 }
  if (current >= 1 && velocity > 0) { current = 1; velocity = 0 }

  if (Math.abs(state.target - current) <= config.settleDistance && Math.abs(velocity) <= config.settleVelocity) {
    current = state.target
    velocity = 0
  }

  return { current: clampProgress(current), target: clampProgress(state.target), velocity }
}

export function injectScrollVelocity(currentVelocity: number, targetDelta: number, elapsedSeconds: number) {
  const elapsed = Math.max(1 / 240, Math.min(.12, elapsedSeconds || 0))
  const inputVelocity = Math.max(-3, Math.min(3, targetDelta / elapsed))
  return currentVelocity * .78 + inputVelocity * .11
}

export function isInertialProgressSettled(state: InertialProgressState, config = defaultInertialProgressConfig) {
  return Math.abs(state.target - state.current) <= config.settleDistance && Math.abs(state.velocity) <= config.settleVelocity
}
