import { createPinia, setActivePinia } from 'pinia'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { useAuthStore } from './auth'

function jwt(expiresInSeconds = 7_200) {
  const encode = (value: unknown) => btoa(JSON.stringify(value)).replace(/=/g, '').replace(/\+/g, '-').replace(/\//g, '_')
  return `${encode({ alg: 'HS256', typ: 'JWT' })}.${encode({ sub: 'admin', exp: Math.floor(Date.now() / 1_000) + expiresInSeconds })}.signature`
}

describe('auth store', () => {
  beforeEach(() => {
    localStorage.clear()
    sessionStorage.clear()
    vi.restoreAllMocks()
    setActivePinia(createPinia())
  })

  it('posts credentials and persists the backend JWT', async () => {
    const accessToken = jwt()
    const fetchMock = vi.fn().mockResolvedValue(new Response(JSON.stringify({
      accessToken, tokenType: 'Bearer', expiresIn: 7200, username: 'admin', roles: ['ROLE_ADMIN'],
    }), { status: 200, headers: { 'Content-Type': 'application/json' } }))
    vi.stubGlobal('fetch', fetchMock)
    const store = useAuthStore()

    await store.login('admin', 'StoragePulse@2026', true)

    expect(fetchMock).toHaveBeenCalledWith(expect.stringMatching(/\/api\/auth\/login$/), expect.objectContaining({ method: 'POST' }))
    expect(store.isAuthenticated).toBe(true)
    expect(localStorage.getItem('storagepulse.token')).toBe(accessToken)
    expect(localStorage.getItem('storagepulse.persistence')).toBe('local')
  })

  it('does not bypass a server-side credential rejection', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({ message: '账号或密码错误' }), {
      status: 401, headers: { 'Content-Type': 'application/json' },
    })))
    const store = useAuthStore()
    await expect(store.login('admin', 'wrong-password')).rejects.toMatchObject({ status: 401 })
    expect(store.isAuthenticated).toBe(false)
  })

  it('rejects incomplete credentials before sending a request', async () => {
    const fetchMock = vi.fn()
    vi.stubGlobal('fetch', fetchMock)
    const store = useAuthStore()
    await expect(store.login('', '123')).rejects.toThrow('至少 4 位密码')
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('uses session storage unless keeping login is explicitly selected', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(new Response(JSON.stringify({
      accessToken: jwt(), tokenType: 'Bearer', expiresIn: 7200, username: 'admin', roles: ['ROLE_ADMIN'],
    }), { status: 200, headers: { 'Content-Type': 'application/json' } })))
    const store = useAuthStore()
    await store.login('admin', 'StoragePulse@2026')
    expect(sessionStorage.getItem('storagepulse.token')).toBeTruthy()
    expect(localStorage.getItem('storagepulse.token')).toBeNull()
  })
})
