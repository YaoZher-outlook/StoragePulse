import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import {
  ApiError,
  warehouseApi,
  type AuthSessionResponse,
  type RegisterCommand,
} from '@/services/api'
import {
  AUTH_SESSION_INVALID_EVENT,
  clearAuthSession,
  decodeJwt,
  invalidateAuthSession,
  isJwtUsable,
  persistAuthSession,
  readAuthSession,
} from '@/utils/authSession'

export const useAuthStore = defineStore('auth', () => {
  const stored = readAuthSession()
  if (stored.token && !isJwtUsable(stored.token)) clearAuthSession()

  const token = ref(isJwtUsable(stored.token) ? stored.token : '')
  const username = ref(token.value ? stored.username : '')
  const email = ref('')
  const roles = ref<string[]>([])
  const isAuthenticated = computed(() => Boolean(token.value) && isJwtUsable(token.value))
  let expiryTimer = 0
  let validatedToken = ''

  function cancelExpiryTimer() {
    if (expiryTimer) window.clearTimeout(expiryTimer)
    expiryTimer = 0
  }

  function scheduleExpiry() {
    cancelExpiryTimer()
    const expiration = decodeJwt(token.value)?.exp
    if (!expiration) return
    const delay = expiration * 1_000 - Date.now()
    if (delay <= 0) {
      invalidateAuthSession('expired')
      return
    }
    expiryTimer = window.setTimeout(() => invalidateAuthSession('expired'), Math.min(delay, 2_147_000_000))
  }

  function applySession(session: AuthSessionResponse, remember: boolean) {
    if (!session.accessToken || !isJwtUsable(session.accessToken, Date.now(), 0)) {
      throw new Error('服务器返回了无效或已过期的访问令牌')
    }
    token.value = session.accessToken
    username.value = session.username
    email.value = session.email ?? ''
    roles.value = session.roles ?? []
    validatedToken = session.accessToken
    persistAuthSession(token.value, username.value, remember)
    scheduleExpiry()
  }

  async function login(account: string, password: string, remember = false) {
    if (!account.trim() || password.length < 4) throw new Error('请输入账号及至少 4 位密码')
    const session = await warehouseApi.login(account.trim(), password)
    applySession(session, remember)
  }

  async function register(command: RegisterCommand, remember = false) {
    const session = await warehouseApi.registration.register({
      ...command,
      username: command.username.trim(),
      email: command.email.trim().toLowerCase(),
      verificationCode: command.verificationCode.trim(),
    })
    applySession(session, remember)
  }

  async function validateSession() {
    if (!token.value || !isJwtUsable(token.value)) {
      logout()
      return false
    }
    if (validatedToken === token.value) return true
    try {
      const user = await warehouseApi.currentUser()
      username.value = user.username
      email.value = user.email ?? ''
      roles.value = user.roles ?? []
      validatedToken = token.value
      scheduleExpiry()
      return true
    } catch (error) {
      if (error instanceof ApiError && error.status === 401) {
        logout()
        return false
      }
      // 网络暂时不可用时保留尚未过期的本地令牌；任何业务 API
      // 仍必须通过后端 JWT 过滤器，不会因此绕过服务端鉴权。
      return true
    }
  }

  function logout() {
    cancelExpiryTimer()
    validatedToken = ''
    token.value = ''
    username.value = ''
    email.value = ''
    roles.value = []
    clearAuthSession()
  }

  window.addEventListener(AUTH_SESSION_INVALID_EVENT, () => {
    cancelExpiryTimer()
    validatedToken = ''
    token.value = ''
    username.value = ''
    email.value = ''
    roles.value = []
  })
  if (token.value) scheduleExpiry()

  return { token, username, email, roles, isAuthenticated, login, register, validateSession, logout }
})
