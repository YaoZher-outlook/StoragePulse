import { createRouter, createWebHistory, type RouteRecordRaw } from 'vue-router'

const routes: RouteRecordRaw[] = [
  { path: '/', name: 'landing', component: () => import('@/views/ImmersiveLandingView.vue'), meta: { title: '智慧仓储数字孪生' } },
  { path: '/login', name: 'login', component: () => import('@/views/LoginView.vue'), meta: { title: '登录' } },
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

router.beforeEach((to) => {
  document.title = `${String(to.meta.title ?? 'StoragePulse')} · StoragePulse`
  if (to.meta.requiresAuth && !localStorage.getItem('storagepulse.token')) {
    return { name: 'login', query: { redirect: to.fullPath } }
  }
  if (to.name === 'login' && localStorage.getItem('storagepulse.token')) return { name: 'cockpit' }
  return true
})
