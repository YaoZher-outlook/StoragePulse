export const TOKEN_KEY = 'storagepulse.token'
export const USER_KEY = 'storagepulse.user'
export const PERSISTENCE_KEY = 'storagepulse.persistence'
export const AUTH_SESSION_INVALID_EVENT = 'storagepulse:session-invalid'

export interface JwtPayload {
  sub?: string
  exp?: number
  iat?: number
  roles?: string[]
}

export interface StoredAuthSession {
  token: string
  username: string
  remember: boolean
}

function decodeBase64Url(value: string) {
  const normalized = value.replace(/-/g, '+').replace(/_/g, '/')
  const padded = normalized.padEnd(Math.ceil(normalized.length / 4) * 4, '=')
  const bytes = Uint8Array.from(atob(padded), (character) => character.charCodeAt(0))
  return new TextDecoder().decode(bytes)
}

export function decodeJwt(token: string): JwtPayload | undefined {
  try {
    const parts = token.split('.')
    if (parts.length !== 3 || !parts[1]) return undefined
    return JSON.parse(decodeBase64Url(parts[1])) as JwtPayload
  } catch {
    return undefined
  }
}

export function isJwtUsable(token: string, now = Date.now(), clockSkewMs = 15_000) {
  const payload = decodeJwt(token)
  return Boolean(payload?.sub && payload.exp && payload.exp * 1_000 > now + clockSkewMs)
}

export function clearAuthSession() {
  for (const storage of [localStorage, sessionStorage]) {
    storage.removeItem(TOKEN_KEY)
    storage.removeItem(USER_KEY)
    storage.removeItem(PERSISTENCE_KEY)
  }
}

export function readAuthSession(): StoredAuthSession {
  const sessionToken = sessionStorage.getItem(TOKEN_KEY) ?? ''
  if (sessionToken) {
    return {
      token: sessionToken,
      username: sessionStorage.getItem(USER_KEY) ?? decodeJwt(sessionToken)?.sub ?? '',
      remember: false,
    }
  }

  const persistent = localStorage.getItem(PERSISTENCE_KEY) === 'local'
  const token = persistent ? localStorage.getItem(TOKEN_KEY) ?? '' : ''
  return {
    token,
    username: persistent ? localStorage.getItem(USER_KEY) ?? decodeJwt(token)?.sub ?? '' : '',
    remember: persistent,
  }
}

export function persistAuthSession(token: string, username: string, remember: boolean) {
  clearAuthSession()
  const storage = remember ? localStorage : sessionStorage
  storage.setItem(TOKEN_KEY, token)
  storage.setItem(USER_KEY, username)
  storage.setItem(PERSISTENCE_KEY, remember ? 'local' : 'session')
}

export function invalidateAuthSession(reason: 'expired' | 'unauthorized' | 'invalid' = 'invalid') {
  clearAuthSession()
  window.dispatchEvent(new CustomEvent(AUTH_SESSION_INVALID_EVENT, { detail: { reason } }))
}
