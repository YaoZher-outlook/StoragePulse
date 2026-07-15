import { beforeEach, describe, expect, it, vi } from 'vitest'
import { ApiError, warehouseApi, type AgvMutation, type ShelfMutation } from './api'
import { persistAuthSession } from '@/utils/authSession'

function jsonResponse(value: unknown, status = 200) {
  return new Response(JSON.stringify(value), { status, headers: { 'Content-Type': 'application/json' } })
}

describe('warehouse REST contract', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    persistAuthSession('jwt-test-token', 'admin', true)
  })

  it('sends the complete backend AGV request DTO', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse({ id: 6, code: 'AGV-06' }, 201))
    vi.stubGlobal('fetch', fetchMock)
    const input: AgvMutation = { code: 'AGV-06', name: '六号搬运车', gridX: 12, gridY: 8, batteryLevel: 96, enabled: true }

    await warehouseApi.agvs.create(input)

    const [url, init] = fetchMock.mock.calls[0] as [string, RequestInit]
    expect(url).toBe('http://127.0.0.1:8080/api/agvs')
    expect(init.method).toBe('POST')
    expect(JSON.parse(String(init.body))).toEqual(input)
    expect(new Headers(init.headers).get('Authorization')).toBe('Bearer jwt-test-token')
  })

  it('uses the numeric backend shelf id and exact shelf/inventory DTOs', async () => {
    const fetchMock = vi.fn()
      .mockResolvedValueOnce(jsonResponse({ id: 24, code: 'D-06' }))
      .mockResolvedValueOnce(jsonResponse({ id: 90, shelfId: 24, skuId: 3, quantity: 42, reservedQuantity: 2 }))
    vi.stubGlobal('fetch', fetchMock)
    const shelf: ShelfMutation = { code: 'D-06', name: 'D 区货架 06', zoneCode: 'D', gridX: 28, gridY: 16, capacity: 120, enabled: false }

    await warehouseApi.shelves.update(24, shelf)
    await warehouseApi.shelves.upsertInventory(24, { skuId: 3, quantity: 42 })

    expect(fetchMock.mock.calls[0]?.[0]).toBe('http://127.0.0.1:8080/api/shelves/24')
    expect(JSON.parse(String((fetchMock.mock.calls[0]?.[1] as RequestInit).body))).toEqual(shelf)
    expect(fetchMock.mock.calls[1]?.[0]).toBe('http://127.0.0.1:8080/api/shelves/24/inventory')
    expect(JSON.parse(String((fetchMock.mock.calls[1]?.[1] as RequestInit).body))).toEqual({ skuId: 3, quantity: 42 })
  })

  it('loads persisted events with the server maximum limit', async () => {
    const fetchMock = vi.fn().mockResolvedValue(jsonResponse([]))
    vi.stubGlobal('fetch', fetchMock)

    await warehouseApi.events(9999)

    expect(fetchMock.mock.calls[0]?.[0]).toBe('http://127.0.0.1:8080/api/events?limit=500')
  })

  it('preserves 409 details and trace id for a friendly business-conflict message', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(jsonResponse({ message: '货架仍有库存，不能删除', traceId: 'trace-409' }, 409)))

    await expect(warehouseApi.shelves.remove('24')).rejects.toEqual(expect.objectContaining<ApiError>({
      name: 'ApiError', status: 409, message: '货架仍有库存，不能删除', traceId: 'trace-409',
    }))
  })
})
