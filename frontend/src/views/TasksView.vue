<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { Plus, Search } from '@element-plus/icons-vue'
import { ElMessage } from 'element-plus'
import { useRealtimeStore } from '@/stores/realtime'
import { formatTime, statusTag, taskStatusLabel, taskTypeLabel } from '@/utils/format'
import type { TaskStatus } from '@/types/warehouse'

const realtime = useRealtimeStore()
const keyword = ref('')
const status = ref<TaskStatus | ''>('')
const createVisible = ref(false)
const creating = ref(false)
const storming = ref(false)
const draft = reactive({ shelfId: '1', stationId: '1', skuId: '', quantity: 1, priority: 5 })
const filteredTasks = computed(() => realtime.tasks.filter((task) => {
  const matchKeyword = !keyword.value || `${task.id}${task.origin}${task.destination}${task.agvId}`.toLowerCase().includes(keyword.value.toLowerCase())
  return matchKeyword && (!status.value || task.status === status.value)
}))

async function createTask() {
  creating.value = true
  try {
    const task = await realtime.createTask({
      shelfId: draft.shelfId,
      stationId: draft.stationId,
      skuId: draft.skuId || undefined,
      quantity: draft.quantity,
      priority: draft.priority,
    })
    createVisible.value = false
    ElMessage.success(`任务 ${task.id} 已进入队列`)
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '创建任务失败')
  } finally { creating.value = false }
}

async function orderBurst() {
  storming.value = true
  try {
    const result = await realtime.triggerOrderBurst()
    ElMessage.success(`订单风暴已触发：${result?.created ?? 0} 项任务`)
  } catch (error) { ElMessage.error(error instanceof Error ? error.message : '场景触发失败') }
  finally { storming.value = false }
}

function autoDispatch(taskId: string) {
  const candidate = realtime.agvs.find((agv) => agv.status === 'IDLE') ?? realtime.agvs.find((agv) => ['TO_PICK', 'PICKING', 'TO_STATION'].includes(agv.status))
  if (!candidate) return ElMessage.warning('当前没有可用 AGV')
  realtime.dispatchTask(taskId, candidate.id)
  ElMessage.success(`已分配给 ${candidate.id}`)
}

async function cancel(taskId: string) {
  try {
    await realtime.cancelTask(taskId)
    ElMessage.success('任务已取消')
  } catch (error) {
    ElMessage.error(error instanceof Error ? error.message : '取消失败')
  }
}
</script>

<template>
  <div class="tasks-page page-stack">
    <section class="page-intro"><div><span>WORK ORCHESTRATION</span><h2>任务流转与调度</h2><p>统一查看任务状态，并通过后端调度器自动选择最近空闲 AGV。</p></div><div class="intro-actions"><el-button :loading="storming" @click="orderBurst">订单风暴</el-button><el-button type="primary" :icon="Plus" @click="createVisible = true">创建任务</el-button></div></section>
    <section class="task-summary">
      <div><span>执行中</span><strong>{{ realtime.tasks.filter((task) => task.status === 'RUNNING').length }}</strong></div>
      <div><span>待分配</span><strong>{{ realtime.tasks.filter((task) => ['PENDING', 'REQUEUED'].includes(task.status)).length }}</strong></div>
      <div><span>已完成</span><strong>{{ realtime.tasks.filter((task) => task.status === 'COMPLETED').length }}</strong></div>
      <div><span>异常任务</span><strong class="danger">{{ realtime.tasks.filter((task) => task.status === 'FAILED').length }}</strong></div>
    </section>
    <section class="data-panel">
      <header class="filter-bar">
        <el-input v-model="keyword" :prefix-icon="Search" clearable placeholder="搜索任务、库位或 AGV" />
        <el-select v-model="status" clearable placeholder="全部状态"><el-option v-for="(label, key) in taskStatusLabel" :key="key" :label="label" :value="key" /></el-select>
        <span>共 {{ filteredTasks.length }} 项任务</span>
      </header>
      <el-table :data="filteredTasks" height="560">
        <el-table-column prop="id" label="任务编号" min-width="135" fixed />
        <el-table-column label="类型" width="90"><template #default="scope"><span class="task-type">{{ taskTypeLabel[scope.row.type as keyof typeof taskTypeLabel] }}</span></template></el-table-column>
        <el-table-column label="起点 → 终点" min-width="150"><template #default="scope"><b>{{ scope.row.origin }}</b><span class="path-arrow">→</span><b>{{ scope.row.destination }}</b></template></el-table-column>
        <el-table-column prop="agvId" label="执行设备" width="110"><template #default="scope">{{ scope.row.agvId ?? '尚未分配' }}</template></el-table-column>
        <el-table-column label="优先级" width="90"><template #default="scope"><span :class="`priority priority--${scope.row.priority}`"><i />{{ {high:'高',medium:'中',low:'低'}[scope.row.priority as 'high'] }}</span></template></el-table-column>
        <el-table-column label="进度" min-width="160"><template #default="scope"><div class="table-progress"><el-progress :percentage="Math.round(scope.row.progress)" :stroke-width="6" :show-text="false" /><span>{{ Math.round(scope.row.progress) }}%</span></div></template></el-table-column>
        <el-table-column label="状态" width="100"><template #default="scope"><el-tag :type="statusTag(scope.row.status)" effect="plain">{{ taskStatusLabel[scope.row.status as keyof typeof taskStatusLabel] }}</el-tag></template></el-table-column>
        <el-table-column label="创建时间" min-width="155"><template #default="scope">{{ formatTime(scope.row.createdAt, true) }}</template></el-table-column>
        <el-table-column label="操作" width="150" fixed="right"><template #default="scope"><el-button v-if="['PENDING', 'REQUEUED'].includes(scope.row.status) && realtime.connectionStatus === 'demo'" link type="primary" @click="autoDispatch(scope.row.id)">演示分配</el-button><el-button v-if="['PENDING', 'ASSIGNED', 'RUNNING', 'REQUEUED'].includes(scope.row.status)" link type="danger" @click="cancel(scope.row.id)">取消</el-button><el-button v-else link>查看</el-button></template></el-table-column>
      </el-table>
    </section>

    <el-dialog v-model="createVisible" title="创建仓储任务" width="460px">
      <el-form :model="draft" label-position="top">
        <div class="dialog-grid">
          <el-form-item label="取货货架"><el-select v-model="draft.shelfId" filterable><el-option v-for="shelf in realtime.shelves" :key="shelf.id" :label="`${shelf.id} · ${shelf.zone}`" :value="shelf.backendId ?? shelf.id" /></el-select></el-form-item>
          <el-form-item label="目标工作站"><el-select v-model="draft.stationId"><el-option v-for="station in realtime.stations" :key="station.id" :label="`${station.code} · ${station.name}`" :value="station.id" /></el-select></el-form-item>
        </div>
        <div class="dialog-grid">
          <el-form-item label="SKU（可选）"><el-select v-model="draft.skuId" clearable placeholder="不指定库存"><el-option v-for="sku in realtime.skus" :key="sku.id" :label="`${sku.code} · ${sku.name}`" :value="sku.id" /></el-select></el-form-item>
          <el-form-item label="数量"><el-input-number v-model="draft.quantity" :min="1" :max="100" /></el-form-item>
        </div>
        <el-form-item label="优先级"><el-radio-group v-model="draft.priority"><el-radio-button :value="2">低</el-radio-button><el-radio-button :value="5">中</el-radio-button><el-radio-button :value="9">高</el-radio-button></el-radio-group></el-form-item>
      </el-form>
      <template #footer><el-button @click="createVisible = false">取消</el-button><el-button type="primary" :loading="creating" @click="createTask">提交任务</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.task-summary { display: grid; grid-template-columns: repeat(4, 1fr); border: 1px solid var(--line); border-radius: var(--radius-lg); background: var(--panel); box-shadow: var(--shadow-card); }
.task-summary div { display: flex; align-items: center; justify-content: space-between; padding: 20px 25px; border-right: 1px solid var(--line); }.task-summary div:last-child { border: 0; }.task-summary span { color: var(--ink-muted); font-size: 11px; }.task-summary strong { font: 680 24px/1 var(--font-display); }.task-summary .danger { color: #dd5e6b; }
.data-panel { overflow: hidden; border: 1px solid var(--line); border-radius: var(--radius-lg); background: var(--panel); box-shadow: var(--shadow-card); }
.filter-bar { display: flex; align-items: center; gap: 10px; padding: 15px; border-bottom: 1px solid var(--line); }.filter-bar :deep(.el-input) { width: 270px; }.filter-bar :deep(.el-select) { width: 140px; }.filter-bar > span { margin-left: auto; color: var(--ink-muted); font-size: 10px; }
.data-panel :deep(.el-table) { --el-table-border-color: var(--line-soft); --el-table-header-bg-color: var(--panel-soft); --el-table-tr-bg-color: var(--panel); color: var(--ink); font-size: 10px; }.data-panel :deep(.el-table th) { color: var(--ink-muted); font-size: 9px; font-weight: 650; }
.task-type { padding: 5px 8px; color: var(--cyan-700); border-radius: 5px; background: #e9f6f7; font-size: 9px; }.path-arrow { margin: 0 8px; color: var(--ink-faint); }
.priority { display: inline-flex; align-items: center; gap: 5px; color: var(--ink-muted); font-size: 9px; }.priority i { width: 6px; height: 6px; border-radius: 50%; background: #91a1a5; }.priority--high i { background: #e65c6c; }.priority--medium i { background: #f2a64f; }.priority--low i { background: #4bb990; }
.table-progress { display: flex; align-items: center; gap: 8px; }.table-progress :deep(.el-progress) { width: 90px; }.table-progress span { color: var(--ink-muted); font-size: 8px; }
.dialog-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 12px; }
@media (max-width: 750px) { .task-summary { grid-template-columns: 1fr 1fr; }.task-summary div:nth-child(2) { border-right: 0; }.task-summary div:nth-child(-n+2) { border-bottom: 1px solid var(--line); }.filter-bar { flex-wrap: wrap; }.filter-bar :deep(.el-input) { width: 100%; } }
</style>
