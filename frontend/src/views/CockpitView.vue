<script setup lang="ts">
import { computed } from 'vue'
import { Bell, Box, DataLine, Goods, Van } from '@element-plus/icons-vue'
import MetricCard from '@/components/common/MetricCard.vue'
import WarehouseScene from '@/components/warehouse/WarehouseScene.vue'
import { useRealtimeStore } from '@/stores/realtime'
import { formatTime, statusTag, taskStatusLabel, taskTypeLabel } from '@/utils/format'

const realtime = useRealtimeStore()
const recentTasks = computed(() => realtime.tasks.slice(0, 6))
const trendPoints = [34, 39, 37, 48, 45, 56, 61, 58, 72, 69, 81, 88]
const trendPath = trendPoints.map((value, index) => `${index ? 'L' : 'M'} ${index * 100 / (trendPoints.length - 1)} ${100 - value}`).join(' ')
</script>

<template>
  <div class="cockpit page-stack">
    <section class="metric-grid">
      <MetricCard label="当前吞吐量" :value="realtime.throughput.toLocaleString()" unit="件 / 小时" trend="较昨日同时段 +8.4%" tone="cyan" :icon="DataLine" />
      <MetricCard label="在线 AGV" :value="realtime.runningAgvs" :unit="`/ ${realtime.agvs.length} 台`" trend="设备可用率 98.6%" tone="green" :icon="Van" />
      <MetricCard label="活跃任务" :value="realtime.activeTasks" unit="项" trend="2 项等待分配" tone="violet" :icon="Box" />
      <MetricCard label="平均库位占用" :value="realtime.averageOccupancy" unit="%" trend="B 区接近容量阈值" tone="orange" :icon="Goods" />
    </section>

    <section class="cockpit-grid cockpit-grid--hero">
      <article class="panel twin-panel">
        <header class="panel__header"><div><span>LIVE SPATIAL VIEW</span><h2>一号仓实时数字孪生</h2></div><div class="legend"><span><i class="running" />运行</span><span><i class="charging" />充电</span><span><i class="shelf" />库位</span></div></header>
        <div class="twin-panel__scene"><WarehouseScene :agvs="realtime.agvs" :shelves="realtime.shelves" :tasks="realtime.tasks" :stations="realtime.stations" /></div>
        <footer><div><span>实时事件</span><strong>{{ realtime.eventsPerMinute }} <small>/ min</small></strong></div><div><span>最后同步</span><strong>{{ formatTime(realtime.lastEventAt) }}</strong></div><div><span>场景对象</span><strong>{{ realtime.agvs.length + realtime.shelves.length + 72 }}</strong></div></footer>
      </article>

      <article class="panel alert-panel">
        <header class="panel__header"><div><span>ATTENTION</span><h2>实时异常</h2></div><RouterLink to="/history">全部事件</RouterLink></header>
        <div class="alert-count"><Bell /><div><strong>{{ realtime.unhandledAlerts }}</strong><span>条待处理</span></div></div>
        <div class="alert-list">
          <div v-for="alert in realtime.alerts.slice(0, 4)" :key="alert.id" class="alert-item" :class="`alert-item--${alert.level}`">
            <i /><div><strong>{{ alert.source }}</strong><p>{{ alert.message }}</p><span>{{ formatTime(alert.timestamp) }}</span></div>
            <el-button v-if="!alert.handled" text size="small" @click="realtime.handleAlert(alert.id)">本地确认</el-button><small v-else>已处理</small>
          </div>
        </div>
      </article>
    </section>

    <section class="cockpit-grid cockpit-grid--bottom">
      <article class="panel task-panel">
        <header class="panel__header"><div><span>WORK QUEUE</span><h2>任务执行队列</h2></div><RouterLink to="/tasks">任务中心</RouterLink></header>
        <el-table :data="recentTasks" size="small">
          <el-table-column prop="id" label="任务编号" min-width="120" />
          <el-table-column label="类型" width="76"><template #default="scope">{{ taskTypeLabel[scope.row.type as keyof typeof taskTypeLabel] }}</template></el-table-column>
          <el-table-column label="路径" min-width="110"><template #default="scope">{{ scope.row.origin }} → {{ scope.row.destination }}</template></el-table-column>
          <el-table-column label="AGV" width="90"><template #default="scope">{{ scope.row.agvId ?? '—' }}</template></el-table-column>
          <el-table-column label="进度" min-width="145"><template #default="scope"><el-progress :percentage="Math.round(scope.row.progress)" :stroke-width="5" :show-text="false" /><span class="progress-copy">{{ Math.round(scope.row.progress) }}%</span></template></el-table-column>
          <el-table-column label="状态" width="90"><template #default="scope"><el-tag :type="statusTag(scope.row.status)" effect="plain" size="small">{{ taskStatusLabel[scope.row.status as keyof typeof taskStatusLabel] }}</el-tag></template></el-table-column>
        </el-table>
      </article>

      <article class="panel throughput-panel">
        <header class="panel__header"><div><span>THROUGHPUT / 12H</span><h2>出入库趋势</h2></div><b>+8.4%</b></header>
        <div class="throughput-panel__value"><strong>{{ realtime.throughput.toLocaleString() }}</strong><span>当前每小时处理能力</span></div>
        <svg viewBox="0 0 100 100" preserveAspectRatio="none" aria-label="吞吐趋势图">
          <defs><linearGradient id="chart-fill" x1="0" y1="0" x2="0" y2="1"><stop offset="0" stop-color="#1bb9d5" stop-opacity=".35"/><stop offset="1" stop-color="#1bb9d5" stop-opacity="0"/></linearGradient></defs>
          <path :d="`${trendPath} L 100 100 L 0 100 Z`" fill="url(#chart-fill)" />
          <path :d="trendPath" fill="none" stroke="#18aeca" stroke-width="2" vector-effect="non-scaling-stroke" />
        </svg>
        <div class="chart-labels"><span>08:00</span><span>12:00</span><span>16:00</span><span>20:00</span></div>
      </article>
    </section>
  </div>
</template>

<style scoped>
.metric-grid { display: grid; grid-template-columns: repeat(4, 1fr); gap: 15px; }
.cockpit-grid { display: grid; gap: 15px; }
.cockpit-grid--hero { grid-template-columns: minmax(0, 1fr) 305px; }
.cockpit-grid--bottom { grid-template-columns: minmax(0, 1.55fr) minmax(300px, .45fr); }
.panel { min-width: 0; overflow: hidden; border: 1px solid var(--line); border-radius: var(--radius-lg); background: var(--panel); box-shadow: var(--shadow-card); }
.panel__header { display: flex; align-items: center; justify-content: space-between; min-height: 69px; padding: 15px 19px; border-bottom: 1px solid var(--line-soft); }
.panel__header span { display: block; margin-bottom: 5px; color: var(--cyan-600); font: 700 7px/1 var(--font-display); letter-spacing: .15em; }
.panel__header h2 { margin: 0; color: var(--ink-strong); font: 650 15px/1 var(--font-display); letter-spacing: -.025em; }
.panel__header a { color: var(--cyan-700); font-size: 10px; text-decoration: none; }
.legend { display: flex; align-items: center; gap: 13px; }
.legend span { display: flex; align-items: center; gap: 5px; margin: 0; color: var(--ink-muted); font: 500 9px/1 var(--font-body); letter-spacing: 0; }
.legend i { width: 6px; height: 6px; border-radius: 50%; }
.legend .running { background: #13bddb; }.legend .charging { background: #ff9d4d; }.legend .shelf { background: #397582; }
.twin-panel__scene { height: 440px; background: #e6eded; }
.twin-panel footer { display: grid; grid-template-columns: repeat(3, 1fr); border-top: 1px solid var(--line-soft); }
.twin-panel footer div { display: grid; gap: 5px; padding: 14px 19px; border-right: 1px solid var(--line-soft); }
.twin-panel footer div:last-child { border: 0; }
.twin-panel footer span { color: var(--ink-muted); font-size: 9px; }
.twin-panel footer strong { color: var(--ink); font: 640 14px/1 var(--font-display); }
.twin-panel footer small { color: var(--ink-muted); font-size: 8px; }
.alert-count { display: flex; align-items: center; gap: 15px; margin: 18px; padding: 16px; color: #dc7140; border-radius: 12px; background: #fff3eb; }
.alert-count > svg { width: 24px; }.alert-count div { display: flex; align-items: baseline; gap: 6px; }.alert-count strong { font: 700 25px/1 var(--font-display); }.alert-count span { font-size: 10px; }
.alert-list { display: grid; padding: 0 18px 15px; }
.alert-item { display: grid; grid-template-columns: 8px 1fr auto; align-items: flex-start; gap: 9px; padding: 14px 0; border-bottom: 1px solid var(--line-soft); }
.alert-item > i { width: 7px; height: 7px; margin-top: 4px; border-radius: 50%; background: #59a9bb; }
.alert-item--warning > i { background: #f49a4e; }.alert-item--critical > i { background: #e95e6d; }
.alert-item div { min-width: 0; }.alert-item strong { color: var(--ink); font-size: 10px; }.alert-item p { margin: 4px 0; overflow: hidden; color: var(--ink-muted); font-size: 10px; white-space: nowrap; text-overflow: ellipsis; }.alert-item span, .alert-item small { color: var(--ink-faint); font-size: 8px; }
.task-panel :deep(.el-table) { --el-table-border-color: var(--line-soft); --el-table-header-bg-color: var(--panel-soft); --el-table-tr-bg-color: transparent; padding: 0 10px 10px; color: var(--ink); font-size: 10px; }
.progress-copy { display: inline-block; margin-top: 3px; color: var(--ink-muted); font-size: 8px; }
.throughput-panel__value { display: grid; gap: 6px; padding: 22px 20px 0; }.throughput-panel__value strong { font: 700 28px/1 var(--font-display); }.throughput-panel__value span { color: var(--ink-muted); font-size: 9px; }.throughput-panel .panel__header b { color: #24a477; font-size: 10px; }
.throughput-panel svg { width: calc(100% - 40px); height: 125px; margin: 20px 20px 0; overflow: visible; }
.chart-labels { display: flex; justify-content: space-between; padding: 9px 20px 18px; color: var(--ink-faint); font-size: 8px; }
@media (max-width: 1200px) { .metric-grid { grid-template-columns: 1fr 1fr; } .cockpit-grid--hero, .cockpit-grid--bottom { grid-template-columns: 1fr; } }
@media (max-width: 620px) { .metric-grid { grid-template-columns: 1fr; } .twin-panel__scene { height: 360px; } .legend { display: none; } }
</style>
