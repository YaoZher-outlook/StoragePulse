import { afterEach, vi } from 'vitest'
import { config } from '@vue/test-utils'

config.global.stubs = { transition: false, 'router-link': true }

class ResizeObserverMock {
  observe = vi.fn()
  unobserve = vi.fn()
  disconnect = vi.fn()
}

vi.stubGlobal('ResizeObserver', ResizeObserverMock)

afterEach(() => {
  localStorage.clear()
  vi.restoreAllMocks()
})
