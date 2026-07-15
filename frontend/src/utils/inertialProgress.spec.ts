import { describe, expect, it } from 'vitest'
import {
  advanceInertialProgress, clampProgress, injectScrollVelocity, isInertialProgressSettled,
  type InertialProgressState,
} from './inertialProgress'

describe('inertial frame progress', () => {
  it('clamps malformed and out-of-range progress', () => {
    expect(clampProgress(-.4)).toBe(0)
    expect(clampProgress(1.4)).toBe(1)
    expect(clampProgress(Number.NaN)).toBe(0)
  })

  it('approaches the wheel target smoothly and settles exactly', () => {
    let state: InertialProgressState = { current: 0, target: .72, velocity: 0 }
    const first = advanceInertialProgress(state, 1 / 60)
    expect(first.current).toBeGreaterThan(0)
    expect(first.current).toBeLessThan(.72)
    state = first
    for (let index = 0; index < 240; index += 1) state = advanceInertialProgress(state, 1 / 60)
    expect(state.current).toBeCloseTo(.72, 4)
    expect(isInertialProgressSettled(state)).toBe(true)
  })

  it('keeps velocity bounded after a large wheel jump', () => {
    const velocity = injectScrollVelocity(0, 1, 1 / 240)
    expect(velocity).toBeGreaterThan(0)
    expect(velocity).toBeLessThanOrEqual(.33)
  })

  it('does not overshoot the sequence boundaries', () => {
    const end = advanceInertialProgress({ current: .999, target: 1, velocity: 2 }, 1 / 20)
    const start = advanceInertialProgress({ current: .001, target: 0, velocity: -2 }, 1 / 20)
    expect(end.current).toBe(1)
    expect(start.current).toBe(0)
  })
})
