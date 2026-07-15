import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'
import { ApiError, warehouseApi } from '@/services/api'
import { clearAuthSession, isJwtUsable, readAuthSession } from '@/utils/authSession'

const routes: RouteRecordRaw[] = [
  { path: '/', name: 'landing', component: () => import('@/views/ImmersiveLandingView.vue'), meta: { title: '智慧仓储数字孪生' } },
  { path: '/login', name: 'login', component: () => import('@/views/LoginView.vue'), meta: { title: '登录' } },
  { path: '/register', name: 'register', component: () => import('@/views/RegisterView.vue'), meta: { title: '创建账户' } },
  { path: '/cockpit', name: 'cockpit', component: () => import('@/views/CockpitView.vue'), meta: { title: '运营驾驶舱', shell: true, requiresAuth: true } },
  { path: '/tasks', name: 'tasks', component: () => import('@/views/TasksView.vue'), meta: { title: '任务中心', shell: true, requiresAuth: true } },
  { path: '/agv', name: 'agv', component: () => import('@/views/AgvView.vue'), meta: { title: 'AGV 集群', shell: true, requiresAuth: true } },
  { path: '/shelves', name: 'shelves', component: () => import('@/views/ShelvesView.vue'), meta: { title: '库位监控', shell: true, requiresAuth: true } },
  { path: '/history', name: 'history', component: () => import('@/views/HistoryView.vue'), meta: { title: '事件追溯', shell: true, requiresAuth: true } },
  { path: '/capture', name: 'capture', component: () => import('@/views/CaptureView.vue'), meta: { title: '帧捕获工作台' } },
  { path: '/:pathMatch(.*)*', name: 'not-found', component: () => import('@/views/NotFoundView.vue'), meta: { title: '页面不存在' } },
]

export const router = createRouter({
  history: createWebHistory(import.meta.env.BASE_URL),
  routes,
  scrollBehavior: () => ({ top: 0 }),
})

let validatedToken = ''

async function validateStoredToken() {
  const token = readAuthSession().token
  if (!token || !isJwtUsable(token)) {
    validatedToken = ''
    clearAuthSession()
    return false
  }
  if (validatedToken === token) return true
  try {
    await warehouseApi.currentUser()
    validatedToken = token
    return true
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) {
      validatedToken = ''
      clearAuthSession()
      return false
    }
    // 后端暂时不可达时允许进入壳层，但所有数据请求仍由服务端鉴权。
    return true
  }
}

router.beforeEach(async (to) => {
  document.title = `${String(to.meta.title ?? 'StoragePulse')} · StoragePulse`
  if (to.meta.requiresAuth && !await validateStoredToken()) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if ((to.name === 'login' || to.name === 'register') && await validateStoredToken()) return { name: 'cockpit' }
  return true
})
