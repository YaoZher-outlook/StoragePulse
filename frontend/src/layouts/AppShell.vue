<script setup lang="ts">
import { computed, onMounted, onUnmounted, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import {
  Box, Clock, DataBoard, Expand, Fold, Goods, Operation, SwitchButton, Van,
} from '@element-plus/icons-vue'
import BrandMark from '@/components/common/BrandMark.vue'
import ConnectionBadge from '@/components/common/ConnectionBadge.vue'
import { useAuthStore } from '@/stores/auth'
import { useRealtimeStore } from '@/stores/realtime'

defineSlots<{ default(): unknown }>()
const route = useRoute()
const router = useRouter()
const auth = useAuthStore()
const realtime = useRealtimeStore()
const collapsed = ref(false)
const clock = ref(new Date())
let clockTimer: number | undefined

const nav = [
  { path: '/cockpit', label: '运营驾驶舱', icon: DataBoard },
  { path: '/tasks', label: '任务中心', icon: Operation },
  { path: '/agv', label: 'AGV 集群', icon: Van },
  { path: '/shelves', label: '库位监控', icon: Goods },
  { path: '/history', label: '事件追溯', icon: Clock },
]
const currentTitle = computed(() => String(route.meta.title ?? 'StoragePulse'))

onMounted(() => {
  realtime.connect()
  clockTimer = window.setInterval(() => (clock.value = new Date()), 1_000)
  window.addEventListener('storagepulse:unauthorized', logout)
})
onUnmounted(() => {
  if (clockTimer) window.clearInterval(clockTimer)
  window.removeEventListener('storagepulse:unauthorized', logout)
  realtime.disconnect()
})

function logout() {
  auth.logout()
  router.replace('/login')
}
</script>

<template>
  <div class="app-shell" :class="{ 'app-shell--collapsed': collapsed }">
    <aside class="sidebar">
      <RouterLink class="sidebar__brand" to="/">
        <BrandMark :compact="collapsed" inverted />
      </RouterLink>
      <nav class="sidebar__nav" aria-label="主导航">
        <RouterLink v-for="item in nav" :key="item.path" :to="item.path" :title="item.label">
          <component :is="item.icon" />
          <span>{{ item.label }}</span>
        </RouterLink>
      </nav>
      <div class="sidebar__footer">
        <div v-if="!collapsed" class="sidebar__site"><Box /><span><small>当前仓库</small>上海 · 临港一号仓</span></div>
        <button class="sidebar__collapse" type="button" @click="collapsed = !collapsed">
          <component :is="collapsed ? Expand : Fold" />
        </button>
      </div>
    </aside>

    <main class="shell-main">
      <header class="topbar">
        <div>
          <p>STORAGEPULSE / {{ route.name }}</p>
          <h1>{{ currentTitle }}</h1>
        </div>
        <div class="topbar__right">
          <div class="topbar__clock"><span>{{ clock.toLocaleDateString('zh-CN') }}</span>{{ clock.toLocaleTimeString('zh-CN', { hour12: false }) }}</div>
          <ConnectionBadge :status="realtime.connectionStatus" />
          <el-dropdown trigger="click">
            <button class="user-button" type="button"><span>{{ auth.username.slice(0, 1).toUpperCase() }}</span><b>{{ auth.username }}</b></button>
            <template #dropdown>
              <el-dropdown-menu><el-dropdown-item :icon="SwitchButton" @click="logout">退出登录</el-dropdown-item></el-dropdown-menu>
            </template>
          </el-dropdown>
        </div>
      </header>
      <div class="page-container"><slot /></div>
    </main>
  </div>
</template>

<style scoped>
.app-shell { --sidebar-width: 246px; min-height: 100vh; background: var(--page); }
.sidebar { position: fixed; z-index: 20; inset: 0 auto 0 0; display: flex; flex-direction: column; width: var(--sidebar-width); padding: 22px 14px 16px; color: #dceef5; background: #09171f; border-right: 1px solid #17303b; transition: width .28s ease; }
.sidebar__brand { display: flex; height: 55px; padding: 2px 9px; text-decoration: none; }
.sidebar__nav { display: grid; gap: 6px; margin-top: 25px; }
.sidebar__nav a { position: relative; display: flex; align-items: center; gap: 13px; min-height: 46px; padding: 0 13px; color: #8ea8b3; border-radius: 12px; font-size: 13px; font-weight: 560; text-decoration: none; transition: .2s ease; }
.sidebar__nav a::before { content: ''; position: absolute; left: -14px; width: 3px; height: 20px; border-radius: 0 4px 4px 0; background: transparent; }
.sidebar__nav a:hover { color: #eaf9ff; background: #102630; }
.sidebar__nav a.router-link-active { color: #f4fcff; background: linear-gradient(90deg, #12323e, #10242d); }
.sidebar__nav a.router-link-active::before { background: var(--cyan-400); box-shadow: 0 0 12px var(--cyan-400); }
.sidebar__nav svg { width: 18px; height: 18px; flex: none; }
.sidebar__footer { display: flex; align-items: center; gap: 8px; margin-top: auto; padding-top: 16px; border-top: 1px solid #17303b; }
.sidebar__site { display: flex; align-items: center; gap: 10px; min-width: 0; flex: 1; padding: 0 6px; font-size: 11px; }
.sidebar__site svg { width: 18px; color: var(--cyan-400); }
.sidebar__site span { display: grid; gap: 3px; white-space: nowrap; }
.sidebar__site small { color: #66818d; font-size: 9px; }
.sidebar__collapse { display: grid; place-items: center; width: 34px; height: 34px; color: #8da7b2; border: 1px solid #23404c; border-radius: 10px; background: #10242d; cursor: pointer; }
.sidebar__collapse svg { width: 15px; }
.shell-main { min-height: 100vh; margin-left: var(--sidebar-width); transition: margin .28s ease; }
.topbar { position: sticky; z-index: 15; top: 0; display: flex; justify-content: space-between; align-items: center; min-height: 84px; padding: 14px 28px; border-bottom: 1px solid var(--line); background: color-mix(in srgb, var(--page) 88%, transparent); backdrop-filter: blur(16px); }
.topbar p { margin: 0 0 5px; color: var(--ink-faint); font: 600 9px/1 var(--font-display); letter-spacing: .16em; text-transform: uppercase; }
.topbar h1 { margin: 0; color: var(--ink-strong); font: 670 21px/1.15 var(--font-display); letter-spacing: -.025em; }
.topbar__right { display: flex; align-items: center; gap: 13px; }
.topbar__clock { display: grid; gap: 2px; padding-right: 14px; color: var(--ink); font: 650 12px/1 var(--font-display); text-align: right; border-right: 1px solid var(--line); }
.topbar__clock span { color: var(--ink-muted); font: 500 9px/1 var(--font-body); }
.user-button { display: flex; align-items: center; gap: 8px; color: var(--ink); border: 0; background: transparent; cursor: pointer; }
.user-button > span { display: grid; place-items: center; width: 34px; height: 34px; color: #e8fbff; border-radius: 10px; background: #173e4c; font: 700 13px/1 var(--font-display); }
.user-button b { max-width: 85px; overflow: hidden; font-size: 11px; text-overflow: ellipsis; }
.page-container { padding: 24px 28px 40px; }
.app-shell--collapsed { --sidebar-width: 74px; }
.app-shell--collapsed .sidebar__nav a { justify-content: center; padding: 0; }
.app-shell--collapsed .sidebar__nav span { display: none; }
.app-shell--collapsed .sidebar__footer { justify-content: center; }
@media (max-width: 900px) {
  .app-shell { --sidebar-width: 74px; }
  .sidebar__nav a { justify-content: center; padding: 0; }
  .sidebar__nav span, .sidebar__site { display: none; }
  .topbar__clock { display: none; }
}
@media (max-width: 620px) {
  .app-shell { --sidebar-width: 0px; }
  .sidebar { display: none; }
  .topbar { padding: 12px 16px; }
  .topbar__right { gap: 7px; }
  .user-button b { display: none; }
  .page-container { padding: 16px; }
}
</style>
