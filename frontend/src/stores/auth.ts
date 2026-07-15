import { computed, ref } from 'vue'
import { defineStore } from 'pinia'
import { warehouseApi } from '@/services/api'

const TOKEN_KEY = 'storagepulse.token'
const USER_KEY = 'storagepulse.user'

export const useAuthStore = defineStore('auth', () => {
  const token = ref(localStorage.getItem(TOKEN_KEY) ?? '')
  const username = ref(localStorage.getItem(USER_KEY) ?? '')
  const isAuthenticated = computed(() => Boolean(token.value))

  async function login(account: string, password: string) {
    if (!account.trim() || password.length < 4) throw new Error('请输入账号及至少 4 位密码')
    try {
      const session = await warehouseApi.login(account.trim(), password)
      const accessToken = session.accessToken ?? session.token
      if (!accessToken) throw new Error('登录响应缺少访问令牌')
      token.value = accessToken
      username.value = session.username ?? session.user?.username ?? account.trim()
    } catch (error) {
      // 后端未启动时保留固定演示入口；服务端明确返回 4xx 时不降级绕过认证。
      if (!(error instanceof TypeError) || account.trim() !== 'admin' || password !== 'StoragePulse@2026') throw error
      await new Promise((resolve) => window.setTimeout(resolve, 350))
      token.value = `demo-${crypto.randomUUID()}`
      username.value = 'admin'
    }
    localStorage.setItem(TOKEN_KEY, token.value)
    localStorage.setItem(USER_KEY, username.value)
  }

  function logout() {
    token.value = ''
    username.value = ''
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
  }

  return { token, username, isAuthenticated, login, logout }
})
