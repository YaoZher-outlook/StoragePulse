<script setup lang="ts">
import { computed, onMounted, ref } from 'vue'
import { Download, Refresh, Search } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { warehouseApi } from '@/services/api'
import { useRealtimeStore } from '@/stores/realtime'
import type { TimelineEvent } from '@/types/warehouse'
import { formatTime, taskTypeLabel } from '@/utils/format'

const realtime = useRealtimeStore()
const keyword = ref('')
const type = ref('')
const persistedEvents = ref<TimelineEvent[]>([])
const loading = ref(false)
const loadError = ref('')
const isDemo = computed(() => realtime.connectionStatus === 'demo' || localStorage.getItem('storagepulse.token')?.startsWith('demo-'))

interface DisplayEvent {
  id: string
  type: 'alert' | 'task'
  level: 'critical' | 'warning' | 'info'
  title: string
  source: string
  time: string
  detail: string
  traceId?: string
}

const eventTypeLabel: Record<string, string> = {
  TASK_CREATED: '搬运任务已创建', TASK_ASSIGNED: '调度器已分配 AGV', TASK_RUNNING: '搬运任务开始执行',
  TASK_COMPLETED: '搬运任务已完成', TASK_REQUEUED: '任务已重新排队', TASK_CANCELLED: '任务已取消',
  TASK_FAILED: '任务执行失败', AGV_FAULT: 'AGV 发生故障', AGV_OFFLINE: 'AGV 已离线', AGV_RECOVERED: 'AGV 已恢复',
}

function readableDetail(detail?: string | null) {
  if (!detail) return '事件已写入业务审计日志'
  try {
    const value = JSON.parse(detail) as Record<string, unknown>
    const pairs = Object.entries(value).slice(0, 5).map(([key, item]) => `${key}: ${String(item)}`)
    return pairs.length ? pairs.join(' · ') : detail
  } catch { return detail }
}

function mapPersistedEvent(event: TimelineEvent): DisplayEvent {
  const isAlert = event.kind.toUpperCase() === 'ALERT'
  const eventType = event.eventType.toUpperCase()
  return {
    id: `${event.kind}-${event.taskId ?? 'SYSTEM'}-${event.occurredAt}-${event.eventType}`,
    type: isAlert ? 'alert' : 'task',
    level: /FAULT|OFFLINE|FAILED|CRITICAL/.test(eventType) ? 'critical' : isAlert ? 'warning' : 'info',
    title: eventTypeLabel[eventType] ?? event.eventType.replace(/_/g, ' '),
    source: event.taskId ? `任务 #${event.taskId}` : isAlert ? '告警中心' : '调度中心',
    time: event.occurredAt,
    detail: readableDetail(event.detail),
    traceId: event.traceId ?? undefined,
  }
}

function localEvents(): DisplayEvent[] {
  const alerts = realtime.alerts.map((alert) => ({ id: alert.id, type: 'alert' as const, level: alert.level, title: alert.message, source: alert.source, time: alert.timestamp, detail: alert.handled ? '已由操作员确认处理' : '等待操作员确认' }))
  const tasks = realtime.tasks.map((task) => ({ id: task.id, type: 'task' as const, level: task.status === 'FAILED' ? 'critical' as const : 'info' as const, title: `${taskTypeLabel[task.type]}任务 ${task.status === 'COMPLETED' ? '完成' : '状态更新'}`, source: task.agvId ?? '调度中心', time: task.createdAt, detail: `${task.origin} → ${task.destination} · 进度 ${Math.round(task.progress)}%` }))
  return [...alerts, ...tasks]
}

const allEvents = computed<DisplayEvent[]>(() => isDemo.value ? localEvents() : persistedEvents.value.map(mapPersistedEvent))
const events = computed(() => allEvents.value
  .filter((event) => (!type.value || event.type === type.value) && (!keyword.value || `${event.id}${event.title}${event.source}${event.detail}${event.traceId ?? ''}`.toLowerCase().includes(keyword.value.toLowerCase())))
  .sort((a, b) => +new Date(b.time) - +new Date(a.time)))
const summary = computed(() => ({
  total: allEvents.value.length,
  tasks: allEvents.value.filter((event) => event.type === 'task').length,
  alerts: allEvents.value.filter((event) => event.type === 'alert').length,
  critical: allEvents.value.filter((event) => event.level === 'critical').length,
}))

async function loadEvents(showMessage = false) {
  if (isDemo.value) return
  loading.value = true
  loadError.value = ''
  try {
    persistedEvents.value = await warehouseApi.events(500)
    if (showMessage) ElMessage.success(`已刷新 ${persistedEvents.value.length} 条持久化事件`)
  } catch (error) {
    loadError.value = error instanceof Error ? error.message : '事件加载失败'
    ElMessage.error(`无法读取事件历史：${loadError.value}`)
  } finally {
    loading.value = false
  }
}

function exportEvents() {
  if (!events.value.length) return ElMessage.info('当前没有可导出的事件')
  const cell = (value: unknown) => `"${String(value ?? '').replace(/"/g, '""')}"`
  const csv = ['时间,类型,事件,来源,详情,Trace ID', ...events.value.map((event) => [event.time, event.type, event.title, event.source, event.detail, event.traceId].map(cell).join(','))].join('\r\n')
  const url = URL.createObjectURL(new Blob([`\uFEFF${csv}`], { type: 'text/csv;charset=utf-8' }))
  const link = document.createElement('a')
  link.href = url
  link.download = `storagepulse-events-${new Date().toISOString().slice(0, 10)}.csv`
  link.click()
  URL.revokeObjectURL(url)
  ElMessage.success('事件报表已导出')
}

onMounted(() => { void loadEvents() })
</script>

<template>
  <div class="history-page page-stack">
    <section class="page-intro"><div><span>EVENT AUDIT TRAIL</span><h2>事件追溯中心</h2><p>直接读取 MySQL 留存的任务事件与告警，刷新页面后仍可重建完整轨迹。</p></div><div class="intro-actions"><el-button :icon="Refresh" :loading="loading" @click="loadEvents(true)">刷新</el-button><el-button :icon="Download" @click="exportEvents">导出 CSV</el-button></div></section>
    <section class="history-summary"><div><span>已载入事件</span><strong>{{ summary.total }}</strong><small>最多 500 条</small></div><div><span>任务变更</span><strong>{{ summary.tasks }}</strong><small>{{ summary.total ? Math.round(summary.tasks / summary.total * 100) : 0 }}%</small></div><div><span>告警事件</span><strong>{{ summary.alerts }}</strong><small>{{ summary.total ? Math.round(summary.alerts / summary.total * 100) : 0 }}%</small></div><div><span>严重异常</span><strong>{{ summary.critical }}</strong><small class="warning">需关注</small></div></section>
    <section class="history-panel">
      <header><el-input v-model="keyword" :prefix-icon="Search" clearable placeholder="搜索事件编号、设备或内容" /><el-select v-model="type" clearable placeholder="全部事件"><el-option label="告警事件" value="alert" /><el-option label="任务事件" value="task" /></el-select><span>查询到 {{ events.length }} 条</span></header>
      <el-alert v-if="loadError" class="history-error" :title="`加载失败：${loadError}`" type="error" show-icon :closable="false" />
      <div v-loading="loading" class="event-timeline">
        <article v-for="(event, index) in events" :key="`${event.type}-${event.id}`" class="event-row" :class="`event-row--${event.level}`">
          <time><strong>{{ formatTime(event.time) }}</strong><span>{{ new Date(event.time).toLocaleDateString('zh-CN') }}</span></time>
          <div class="event-axis"><i /><span v-if="index < events.length - 1" /></div>
          <div class="event-card"><header><div><small>{{ event.type === 'alert' ? 'ALERT EVENT' : 'TASK EVENT' }}</small><h3>{{ event.title }}</h3></div><code>{{ event.traceId ? `TRACE ${event.traceId.slice(0, 8)}` : event.id.split('-').slice(0, 3).join('-') }}</code></header><p>{{ event.detail }}</p><footer><span>来源：{{ event.source }}</span><el-popover placement="left" :width="360" trigger="click"><template #reference><el-button link type="primary">查看详情</el-button></template><dl class="event-detail"><dt>发生时间</dt><dd>{{ event.time }}</dd><dt>Trace ID</dt><dd>{{ event.traceId ?? '无' }}</dd><dt>原始标识</dt><dd>{{ event.id }}</dd></dl></el-popover></footer></div>
        </article>
        <el-empty v-if="!loading && !events.length" :description="isDemo ? '当前没有演示事件' : 'MySQL 中暂无匹配事件'" />
      </div>
    </section>
  </div>
</template>

<style scoped>
.history-summary { display: grid; grid-template-columns: repeat(4, 1fr); border: 1px solid var(--line); border-radius: var(--radius-lg); background: var(--panel); box-shadow: var(--shadow-card); }.history-summary div { display: grid; grid-template-columns: 1fr auto; align-items: end; gap: 8px; padding: 19px 22px; border-right: 1px solid var(--line); }.history-summary div:last-child { border: 0; }.history-summary span { grid-column: 1/-1; color: var(--ink-muted); font-size: 9px; }.history-summary strong { font: 680 23px/1 var(--font-display); }.history-summary small { color: #28a77a; font-size: 8px; }.history-summary .warning { color: #e48745; }
.history-panel { overflow: hidden; border: 1px solid var(--line); border-radius: var(--radius-lg); background: var(--panel); box-shadow: var(--shadow-card); }.history-panel > header { display: flex; align-items: center; gap: 10px; padding: 15px 18px; border-bottom: 1px solid var(--line); }.history-panel > header :deep(.el-input) { width: 300px; }.history-panel > header :deep(.el-select) { width: 135px; }.history-panel > header span { margin-left: auto; color: var(--ink-muted); font-size: 9px; }
.event-timeline { max-width: 950px; padding: 28px 30px 35px; }.event-row { display: grid; grid-template-columns: 105px 20px 1fr; gap: 13px; }.event-row time { display: grid; align-content: start; gap: 5px; padding-top: 7px; text-align: right; }.event-row time strong { color: var(--ink); font: 650 11px/1 var(--font-display); }.event-row time span { color: var(--ink-faint); font-size: 8px; }.event-axis { position: relative; display: flex; justify-content: center; }.event-axis i { position: relative; z-index: 2; width: 9px; height: 9px; margin-top: 9px; border: 2px solid var(--panel); border-radius: 50%; background: #38b6cc; box-shadow: 0 0 0 2px #92ced8; }.event-axis span { position: absolute; top: 17px; bottom: -17px; width: 1px; background: var(--line); }.event-row--warning .event-axis i { background: #ee9a4d; box-shadow: 0 0 0 2px #f1c89e; }.event-row--critical .event-axis i { background: #e35868; box-shadow: 0 0 0 2px #efabb3; }
.event-card { margin-bottom: 13px; padding: 15px 17px; border: 1px solid var(--line-soft); border-radius: 10px; background: var(--panel-soft); }.event-card > header { display: flex; justify-content: space-between; }.event-card small { color: var(--cyan-600); font: 700 7px/1 var(--font-display); letter-spacing: .13em; }.event-card h3 { margin: 7px 0 0; font: 620 12px/1.2 var(--font-body); }.event-card code { align-self: flex-start; color: var(--ink-faint); font-size: 8px; }.event-card p { margin: 11px 0; color: var(--ink-muted); font-size: 9px; }.event-card footer { display: flex; justify-content: space-between; align-items: center; padding-top: 9px; border-top: 1px solid var(--line-soft); }.event-card footer span { color: var(--ink-faint); font-size: 8px; }
.history-error { margin: 16px 18px 0; width: auto; }.event-timeline { min-height: 180px; }.event-detail { display: grid; grid-template-columns: 78px 1fr; gap: 9px; margin: 0; font-size: 11px; }.event-detail dt { color: var(--ink-faint); }.event-detail dd { margin: 0; overflow-wrap: anywhere; color: var(--ink); }
@media (max-width: 700px) { .history-summary { grid-template-columns: 1fr 1fr; }.history-summary div:nth-child(2) { border-right: 0; }.history-summary div:nth-child(-n+2) { border-bottom: 1px solid var(--line); }.history-panel > header { flex-wrap: wrap; }.history-panel > header :deep(.el-input) { width: 100%; }.event-timeline { padding-inline: 12px; }.event-row { grid-template-columns: 72px 15px 1fr; } }
</style>
