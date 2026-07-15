import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useRealtimeStore } from './realtime'
import type { RealtimeEnvelope } from '@/types/warehouse'
import { AUTH_SESSION_INVALID_EVENT, persistAuthSession } from '@/utils/authSession'

function telemetry(sequence: number, x: number): RealtimeEnvelope {
  return {
    eventId: `event-${sequence}-${x}`,
    eventType: 'AGV_TELEMETRY',
    aggregateId: '1',
    sequence,
    occurredAt: `2026-07-14T08:30:0${sequence}.000Z`,
    payload: { agvId: 1, code: 'AGV-01', x, y: 4, batteryLevel: 77, status: 'TO_PICK' },
  }
}

describe('realtime warehouse store', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    setActivePinia(createPinia())
    vi.useFakeTimers()
  })

  it('ingests a backend EventEnvelope and maps grid coordinates', () => {
    const store = useRealtimeStore()
    const fleetSize = store.agvs.length

    expect(store.ingest(telemetry(1, 3.25))).toBe(true)

    expect(store.agvs).toHaveLength(fleetSize)
    expect(store.agvs.find((agv) => agv.id === 'AGV-01')).toMatchObject({ x: 3.25, z: 4, battery: 77, status: 'TO_PICK' })
    expect(store.lastEventAt).toBe('2026-07-14T08:30:01.000Z')
  })

  it('drops stale aggregate sequences and duplicate event ids', () => {
    const store = useRealtimeStore()
    const newest = telemetry(4, 14)
    expect(store.ingest(newest)).toBe(true)
    expect(store.ingest(telemetry(3, 2))).toBe(false)
    expect(store.ingest(newest)).toBe(false)
    expect(store.agvs.find((agv) => agv.id === 'AGV-01')?.x).toBe(14)
  })

  it('treats empty snapshot arrays as the authoritative state', () => {
    const store = useRealtimeStore()
    expect(store.tasks.length).toBeGreaterThan(0)

    store.applySnapshot({ agvs: [], tasks: [], shelves: [], alerts: [], stations: [], skus: [], serverTime: '2026-07-14T09:00:00Z' })

    expect(store.agvs).toEqual([])
    expect(store.tasks).toEqual([])
    expect(store.shelves).toEqual([])
    expect(store.alerts).toEqual([])
  })

  it('restores a snapshot through the real REST adapter', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({
      serverTime: '2026-07-14T09:00:00Z',
      agvs: [{ id: 1, code: 'AGV-01', name: '一号车', status: 'IDLE', gridX: 1, gridY: 2, batteryLevel: 98 }],
      tasks: [], shelves: [], alerts: [], stations: [], skus: [], metrics: { messagesPerSecond: 3 },
    }), { status: 200, headers: { 'Content-Type': 'application/json' } })))
    const store = useRealtimeStore()

    expect(await store.refreshSnapshot()).toBe(true)
    expect(store.backendAvailable).toBe(true)
    expect(store.agvs[0]).toMatchObject({ id: 'AGV-01', backendId: '1', x: 1, z: 2 })
    expect(store.eventsPerMinute).toBe(180)
  })

  it('clears an expired session instead of entering fake data mode', async () => {
    persistAuthSession('expired', 'admin', true)
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ message: 'expired' }), {
      status: 401, headers: { 'Content-Type': 'application/json' },
    })))
    const unauthorized = vi.fn()
    window.addEventListener(AUTH_SESSION_INVALID_EVENT, unauthorized)
    const store = useRealtimeStore()

    await expect(store.refreshSnapshot()).rejects.toMatchObject({ status: 401 })
    expect(localStorage.getItem('storagepulse.token')).toBeNull()
    expect(unauthorized).toHaveBeenCalledOnce()
    window.removeEventListener(AUTH_SESSION_INVALID_EVENT, unauthorized)
  })

  it('advances deterministic demo telemetry when explicitly enabled', () => {
    const store = useRealtimeStore()
    store.startSimulation()
    expect(store.connectionStatus).toBe('demo')
    vi.advanceTimersByTime(700)
    expect(store.eventsPerMinute).toBeGreaterThanOrEqual(170)
    expect(store.eventsPerMinute).toBeLessThanOrEqual(205)
    store.disconnect()
  })
})
