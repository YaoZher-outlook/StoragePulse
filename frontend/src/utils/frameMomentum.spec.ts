import { describe, expect, it } from 'vitest'
import {
  advanceFrameMomentum,
  applyFrameInput,
  clampFrame,
  createFrameMomentumState,
  defaultFrameMomentumConfig,
  registerFrameWheel,
  shouldAnimateFrameMomentum,
  type FrameMomentumState,
} from './frameMomentum'

interface CoastResult {
  state: FrameMomentumState
  samples: Array<{ timestamp: number; position: number; velocity: number; coasting: boolean }>
}

function runUntilSettled(state: FrameMomentumState, startTime: number, frameCount = 48): CoastResult {
  const samples: CoastResult['samples'] = []
  for (let timestamp = startTime; timestamp <= startTime + 650; timestamp += 16) {
    state = advanceFrameMomentum(state, timestamp, frameCount)
    samples.push({ timestamp, position: state.position, velocity: state.velocity, coasting: state.coasting })
  }
  return { state, samples }
}

function forwardGesture() {
  let state = createFrameMomentumState(8)
  state = registerFrameWheel(state, 1_000, 1, 190)
  state = applyFrameInput(state, 12, 1_008, 48)
  state = registerFrameWheel(state, 1_030, 1, 210)
  state = applyFrameInput(state, 16, 1_038, 48)
  return state
}

describe('native-wheel discrete frame momentum', () => {
  it('clamps malformed and out-of-range frame positions', () => {
    expect(clampFrame(-4, 48)).toBe(0)
    expect(clampFrame(80, 48)).toBe(47)
    expect(clampFrame(Number.NaN, 48)).toBe(0)
  })

  it('continues four to eight frames in the release direction for a visible friction window', () => {
    const state = forwardGesture()
    const releasePosition = state.position
    const result = runUntilSettled(state, 1_045)
    const coastSamples = result.samples.filter((sample) => sample.coasting)
    const lastCoast = coastSamples.at(-1)

    expect(coastSamples.length).toBeGreaterThan(10)
    expect(lastCoast).toBeDefined()
    expect(lastCoast!.timestamp - state.lastInputTime).toBeGreaterThanOrEqual(300)
    expect(lastCoast!.timestamp - state.lastInputTime).toBeLessThanOrEqual(500)
    expect(result.state.position - releasePosition).toBeGreaterThanOrEqual(4)
    expect(result.state.position - releasePosition).toBeLessThanOrEqual(8)
    expect(result.samples.every((sample, index) => index === 0 || sample.position >= result.samples[index - 1].position)).toBe(true)
    expect(result.state.velocity).toBe(0)
    expect(result.state.coasting).toBe(false)
  })

  it('uses monotonically decreasing speed after the coast begins', () => {
    const result = runUntilSettled(forwardGesture(), 1_045)
    const speeds = result.samples
      .filter((sample) => sample.coasting)
      .map((sample) => Math.abs(sample.velocity))
    expect(speeds.length).toBeGreaterThan(3)
    expect(speeds.every((speed, index) => index === 0 || speed <= speeds[index - 1] + 0.0001)).toBe(true)
  })

  it('does not let ScrollTrigger micro-updates reset the physical release clock', () => {
    let state = forwardGesture()
    const physicalReleaseTime = state.lastInputTime
    state = advanceFrameMomentum(state, 1_090, 48)
    expect(state.coasting).toBe(true)
    const coastStartTime = state.coastStartTime

    // These represent tiny GSAP progress samples after the final native wheel.
    state = applyFrameInput(state, 16.004, 1_105, 48)
    state = applyFrameInput(state, 16.007, 1_120, 48)
    state = applyFrameInput(state, 16.009, 1_135, 48)
    expect(state.lastInputTime).toBe(physicalReleaseTime)
    expect(state.coasting).toBe(true)
    expect(state.coastStartTime).toBe(coastStartTime)
  })

  it('cancels forward coast immediately when a real reverse wheel arrives', () => {
    let state = forwardGesture()
    state = advanceFrameMomentum(state, 1_100, 48)
    state = advanceFrameMomentum(state, 1_180, 48)
    const forwardPosition = state.position
    expect(state.coasting).toBe(true)

    state = registerFrameWheel(state, 1_190, -1, 190)
    state = applyFrameInput(state, 13, 1_198, 48)
    expect(state.coasting).toBe(false)
    expect(state.direction).toBe(-1)
    expect(state.position).toBeLessThan(forwardPosition)

    const releasePosition = state.position
    const result = runUntilSettled(state, 1_200)
    expect(result.state.position).toBeLessThan(releasePosition)
    expect(result.samples.every((sample, index) => index === 0 || sample.position <= result.samples[index - 1].position)).toBe(true)
  })

  it('does not invent momentum for programmatic progress changes', () => {
    let state = createFrameMomentumState(2)
    state = applyFrameInput(state, 18, 1_000, 48)
    expect(state.position).toBe(18)
    expect(state.lastInputTime).toBe(0)
    expect(shouldAnimateFrameMomentum(state, 1_020)).toBe(false)
    expect(advanceFrameMomentum(state, 2_000, 48)).toEqual(state)
  })

  it('stops at sequence boundaries even when the normal coast budget is larger', () => {
    let end = createFrameMomentumState(45)
    end = registerFrameWheel(end, 1_000, 1, 240)
    end = applyFrameInput(end, 46, 1_008, 48)
    end = runUntilSettled(end, 1_070).state

    let start = createFrameMomentumState(2)
    start = registerFrameWheel(start, 1_000, -1, 240)
    start = applyFrameInput(start, 1, 1_008, 48)
    start = runUntilSettled(start, 1_070).state

    expect(end.position).toBe(47)
    expect(start.position).toBe(0)
  })

  it('keeps the configured user-visible coast contract explicit', () => {
    expect(defaultFrameMomentumConfig.minimumCoastFrames).toBe(4)
    expect(defaultFrameMomentumConfig.maximumCoastFrames).toBe(8)
    expect(defaultFrameMomentumConfig.minimumCoastDurationMs).toBeGreaterThanOrEqual(300)
    expect(defaultFrameMomentumConfig.maximumCoastDurationMs).toBeLessThanOrEqual(500)
  })
})
