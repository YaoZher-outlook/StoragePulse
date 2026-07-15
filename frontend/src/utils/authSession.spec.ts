import { beforeEach, describe, expect, it } from 'vitest'
import {
  clearAuthSession,
  decodeJwt,
  isJwtUsable,
  persistAuthSession,
  readAuthSession,
} from './authSession'

function jwt(subject: string, expiration: number) {
  const encode = (value: unknown) => btoa(JSON.stringify(value)).replace(/=/g, '').replace(/\+/g, '-').replace(/\//g, '_')
  return `${encode({ alg: 'HS256' })}.${encode({ sub: subject, exp: expiration })}.signature`
}

describe('JWT browser session', () => {
  beforeEach(() => clearAuthSession())

  it('decodes the subject and accepts only an unexpired JWT', () => {
    const valid = jwt('operator_01', Math.floor(Date.now() / 1_000) + 300)
    const expired = jwt('operator_01', Math.floor(Date.now() / 1_000) - 1)
    expect(decodeJwt(valid)?.sub).toBe('operator_01')
    expect(isJwtUsable(valid)).toBe(true)
    expect(isJwtUsable(expired)).toBe(false)
    expect(isJwtUsable('demo-not-a-jwt')).toBe(false)
  })

  it('uses sessionStorage by default', () => {
    persistAuthSession('jwt-value', 'operator_01', false)
    expect(readAuthSession()).toEqual({ token: 'jwt-value', username: 'operator_01', remember: false })
    expect(localStorage.getItem('storagepulse.token')).toBeNull()
  })

  it('uses localStorage only after explicit remember consent', () => {
    persistAuthSession('jwt-value', 'operator_01', true)
    expect(readAuthSession()).toEqual({ token: 'jwt-value', username: 'operator_01', remember: true })
    expect(sessionStorage.getItem('storagepulse.token')).toBeNull()
  })
})
