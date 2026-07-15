<script setup lang="ts">
import { computed, reactive, ref } from 'vue'
import { Aim, Odometer as Battery, Lightning, Position, Van } from '@element-plus/icons-vue'
import { ElMessage, ElMessageBox, type FormInstance, type FormRules } from 'element-plus'
import WarehouseScene from '@/components/warehouse/WarehouseScene.vue'
import { ApiError, warehouseApi, type AgvMutation } from '@/services/api'
import { useRealtimeStore } from '@/stores/realtime'
import type { Agv } from '@/types/warehouse'
import { agvStatusLabel, formatTime, statusTag } from '@/utils/format'

const realtime = useRealtimeStore()
const selectedId = ref(realtime.agvs[0]?.id ?? '')
const selected = computed(() => realtime.agvs.find((agv) => agv.id === selectedId.value) ?? realtime.agvs[0])
const statusCounts = computed(() => ({
  active: realtime.agvs.filter((agv) => ['TO_PICK', 'PICKING', 'TO_STATION'].includes(agv.status)).length,
  picking: realtime.agvs.filter((agv) => agv.status === 'PICKING').length,
  idle: realtime.agvs.filter((agv) => agv.status === 'IDLE').length,
  fault: realtime.agvs.filter((agv) => ['FAULT', 'OFFLINE'].includes(agv.status)).length,
}))
const averageBattery = computed(() => realtime.agvs.length ? Math.round(realtime.agvs.reduce((sum, agv) => sum + agv.battery, 0) / realtime.agvs.length) : 0)
const dialogOpen = ref(false)
const dialogMode = ref<'create' | 'edit'>('create')
const saving = ref(false)
const deleting = ref(false)
const formRef = ref<FormInstance>()
const form = reactive<AgvMutation>({ code: '', name: '', gridX: 1, gridY: 1, batteryLevel: 100, enabled: true })
const rules: FormRules<AgvMutation> = {
  code: [{ required: true, message: '请输入设备编码', trigger: 'blur' }],
  name: [{ required: true, message: '请输入设备名称', trigger: 'blur' }],
  gridX: [{ required: true, type: 'number', min: 0, max: 31, message: 'X 坐标范围为 0–31', trigger: 'change' }],
  gridY: [{ required: true, type: 'number', min: 0, max: 21, message: 'Y 坐标范围为 0–21', trigger: 'change' }],
  batteryLevel: [{ required: true, type: 'number', min: 0, max: 100, message: '电量范围为 0–100', trigger: 'change' }],
}

const isDemo = computed(() => realtime.connectionStatus === 'demo' || localStorage.getItem('storagepulse.token')?.startsWith('demo-'))

function resetForm(value?: Agv) {
  Object.assign(form, value ? {
    code: value.id,
    name: value.name,
    gridX: Math.round(value.x),
    gridY: Math.round(value.z),
    batteryLevel: Math.round(value.battery),
    enabled: value.enabled ?? true,
  } : { code: '', name: '', gridX: 1, gridY: 1, batteryLevel: 100, enabled: true })
  formRef.value?.clearValidate()
}

function openCreate() {
  dialogMode.value = 'create'
  resetForm()
  dialogOpen.value = true
}

function openEdit() {
  if (!selected.value) return
  dialogMode.value = 'edit'
  resetForm(selected.value)
  dialogOpen.value = true
}

function showFailure(action: string, error: unknown) {
  const detail = error instanceof Error ? error.message : '未知错误'
  ElMessage.error(error instanceof ApiError && error.status === 409 ? `${action}失败：业务状态冲突，${detail}` : `${action}失败：${detail}`)
}

function localAgv(input: AgvMutation, previous?: Agv): Agv {
  return {
    id: input.code,
    backendId: previous?.backendId,
    name: input.name,
    status: previous?.status ?? 'IDLE',
    battery: input.batteryLevel,
    x: input.gridX,
    z: input.gridY,
    speed: previous?.speed ?? 0,
    taskId: previous?.taskId,
    updatedAt: new Date().toISOString(),
    enabled: input.enabled,
  }
}

async function saveAgv() {
  try { await formRef.value?.validate() } catch { return }
  saving.value = true
  try {
    const input: AgvMutation = { ...form }
    if (dialogMode.value === 'create') {
      if (isDemo.value) {
        if (realtime.agvs.some((item) => item.id === input.code)) throw new Error('设备编码已存在')
        realtime.agvs.push(localAgv(input))
      } else {
        await warehouseApi.agvs.create(input)
        await realtime.refreshSnapshot()
      }
      selectedId.value = input.code
      ElMessage.success('AGV 已创建')
    } else if (selected.value) {
      const current = selected.value
      if (isDemo.value) {
        if (!['IDLE', 'FAULT', 'OFFLINE'].includes(current.status)) throw new ApiError('运行中的 AGV 不能编辑', 409)
        if (realtime.agvs.some((item) => item !== current && item.id === input.code)) throw new ApiError('设备编码已存在', 409)
        Object.assign(current, localAgv(input, current))
      }
      else {
        await warehouseApi.agvs.update(current.backendId ?? current.id, input)
        await realtime.refreshSnapshot()
      }
      selectedId.value = input.code
      ElMessage.success('AGV 信息已更新')
    }
    dialogOpen.value = false
  } catch (error) {
    showFailure(dialogMode.value === 'create' ? '创建' : '更新', error)
  } finally {
    saving.value = false
  }
}

async function deleteSelected() {
  const current = selected.value
  if (!current) return
  try {
    await ElMessageBox.confirm(`确认删除 ${current.id}？存在活动任务或历史关联时后端会拒绝。`, '删除 AGV', { type: 'warning', confirmButtonText: '确认删除', cancelButtonText: '取消' })
  } catch { return }
  deleting.value = true
  try {
    if (isDemo.value && (!['IDLE', 'FAULT', 'OFFLINE'].includes(current.status) || realtime.tasks.some((task) => task.agvId === current.id && ['PENDING', 'REQUEUED', 'ASSIGNED', 'RUNNING'].includes(task.status)))) {
      throw new ApiError('AGV 存在活动任务，不能删除', 409)
    }
    if (!isDemo.value) await warehouseApi.agvs.remove(current.backendId ?? current.id)
    const index = realtime.agvs.findIndex((item) => item.id === current.id)
    if (index >= 0) realtime.agvs.splice(index, 1)
    selectedId.value = realtime.agvs[0]?.id ?? ''
    if (!isDemo.value) await realtime.refreshSnapshot()
    ElMessage.success('AGV 已删除')
  } catch (error) {
    showFailure('删除', error)
  } finally {
    deleting.value = false
  }
}

async function injectFault() {
  try { await realtime.injectAgvFault(selected.value?.id); ElMessage.success('故障场景已注入') }
  catch (error) { showFailure('注入故障', error) }
}

async function recover() {
  if (!selected.value) return
  try { await realtime.recoverAgv(selected.value.id); ElMessage.success('设备已恢复为空闲状态') }
  catch (error) { showFailure('恢复', error) }
}
</script>

<template>
  <div class="agv-page page-stack">
    <section class="page-intro"><div><span>FLEET INTELLIGENCE</span><h2>AGV 机器人集群</h2><p>实时监测位置、电量和任务状态，快速定位设备异常。</p></div><div class="intro-actions"><el-button type="primary" @click="openCreate">新增 AGV</el-button><el-button type="danger" plain :disabled="!selected" @click="injectFault">注入故障</el-button><div class="fleet-health"><i />集群健康度 <strong>98.6%</strong></div></div></section>
    <section class="agv-overview">
      <article class="agv-map"><WarehouseScene :agvs="realtime.agvs" :shelves="realtime.shelves" :tasks="realtime.tasks" :stations="realtime.stations" /></article>
      <aside class="fleet-panel">
        <header><span>FLEET STATUS</span><h3>集群状态</h3></header>
        <div class="fleet-donut" :style="{ '--running': `${statusCounts.active * 10}%` }"><div><strong>{{ realtime.agvs.length }}</strong><span>设备总数</span></div></div>
        <div class="fleet-legend"><span><i class="green" />执行中 <b>{{ statusCounts.active }}</b></span><span><i class="orange" />取货中 <b>{{ statusCounts.picking }}</b></span><span><i class="gray" />空闲 <b>{{ statusCounts.idle }}</b></span><span><i class="red" />故障/离线 <b>{{ statusCounts.fault }}</b></span></div>
        <div class="fleet-stat"><span>平均电量</span><strong>{{ averageBattery }}%</strong></div>
      </aside>
    </section>

    <section class="agv-content">
      <div class="agv-cards">
        <button v-for="agv in realtime.agvs" :key="agv.id" type="button" class="agv-card" :class="{ active: selectedId === agv.id }" @click="selectedId = agv.id">
          <div class="agv-card__top"><span><Van />{{ agv.id }}</span><el-tag :type="statusTag(agv.status)" effect="plain" size="small">{{ agvStatusLabel[agv.status] }}</el-tag></div>
          <strong>{{ agv.name }}</strong>
          <div class="battery-row"><span>电量</span><b>{{ Math.round(agv.battery) }}%</b></div>
          <el-progress :percentage="Math.round(agv.battery)" :stroke-width="5" :show-text="false" :color="agv.battery < 30 ? '#e45e6c' : '#21b993'" />
          <footer><span><Position />x {{ agv.x.toFixed(1) }} · z {{ agv.z.toFixed(1) }}</span><span>{{ agv.speed.toFixed(1) }} m/s</span></footer>
        </button>
      </div>
      <aside v-if="selected" class="device-panel">
        <header><div><span>DEVICE INSPECTOR</span><h3>{{ selected.id }}</h3></div><el-tag :type="statusTag(selected.status)">{{ agvStatusLabel[selected.status] }}</el-tag></header>
        <div class="device-illustration"><Van /><span><i />TELEMETRY LIVE</span></div>
        <dl><div><dt><Battery />剩余电量</dt><dd>{{ Math.round(selected.battery) }}%</dd></div><div><dt><Lightning />当前速度</dt><dd>{{ selected.speed.toFixed(1) }} m/s</dd></div><div><dt><Aim />空间坐标</dt><dd>{{ selected.x.toFixed(1) }}, {{ selected.z.toFixed(1) }}</dd></div><div><dt><Position />执行任务</dt><dd>{{ selected.taskId ?? '暂无' }}</dd></div></dl>
        <p>最后心跳：{{ formatTime(selected.updatedAt, true) }}</p>
        <div class="device-actions"><el-button :disabled="!['FAULT', 'OFFLINE'].includes(selected.status)" @click="recover">恢复设备</el-button><el-button type="primary" @click="openEdit">编辑设备</el-button><el-button class="delete-action" type="danger" plain :loading="deleting" @click="deleteSelected">删除设备</el-button></div>
      </aside>
    </section>

    <el-dialog v-model="dialogOpen" :title="dialogMode === 'create' ? '新增 AGV' : `编辑 ${selected?.id ?? ''}`" width="520px" destroy-on-close>
      <el-form ref="formRef" :model="form" :rules="rules" label-position="top">
        <div class="form-grid">
          <el-form-item label="设备编码" prop="code"><el-input v-model="form.code" maxlength="32" placeholder="例如 AGV-06" /></el-form-item>
          <el-form-item label="设备名称" prop="name"><el-input v-model="form.name" maxlength="64" placeholder="例如 搬运机器人 06" /></el-form-item>
          <el-form-item label="网格 X" prop="gridX"><el-input-number v-model="form.gridX" :min="0" :max="31" /></el-form-item>
          <el-form-item label="网格 Y" prop="gridY"><el-input-number v-model="form.gridY" :min="0" :max="21" /></el-form-item>
          <el-form-item label="当前电量" prop="batteryLevel"><el-input-number v-model="form.batteryLevel" :min="0" :max="100" /><span class="form-suffix">%</span></el-form-item>
          <el-form-item label="参与调度"><el-switch v-model="form.enabled" inline-prompt active-text="启用" inactive-text="停用" /></el-form-item>
        </div>
      </el-form>
      <template #footer><el-button @click="dialogOpen = false">取消</el-button><el-button type="primary" :loading="saving" @click="saveAgv">保存</el-button></template>
    </el-dialog>
  </div>
</template>

<style scoped>
.fleet-health { display: inline-flex; align-items: center; gap: 7px; padding: 10px 13px; color: var(--ink-muted); border: 1px solid var(--line); border-radius: 9px; background: var(--panel); font-size: 10px; }.fleet-health i { width: 7px; height: 7px; border-radius: 50%; background: #28bd87; box-shadow: 0 0 8px #28bd87; }.fleet-health strong { color: #289974; }
.agv-overview { display: grid; grid-template-columns: 1fr 270px; overflow: hidden; border: 1px solid var(--line); border-radius: var(--radius-lg); background: var(--panel); box-shadow: var(--shadow-card); }.agv-map { height: 440px; background: #e6eded; }.fleet-panel { padding: 22px; border-left: 1px solid var(--line); }.fleet-panel header span, .device-panel header span { color: var(--cyan-600); font: 700 7px/1 var(--font-display); letter-spacing: .15em; }.fleet-panel h3, .device-panel h3 { margin: 7px 0 0; font: 650 17px/1 var(--font-display); }
.fleet-donut { display: grid; place-items: center; width: 150px; height: 150px; margin: 32px auto 23px; border-radius: 50%; background: conic-gradient(#1cbf8b var(--running), #f1a350 var(--running) calc(var(--running) + 10%), #b5c0c2 0); }.fleet-donut::before { content: ''; grid-area: 1/1; width: 108px; height: 108px; border-radius: 50%; background: var(--panel); }.fleet-donut div { z-index: 1; grid-area: 1/1; display: grid; gap: 4px; text-align: center; }.fleet-donut strong { font: 700 30px/1 var(--font-display); }.fleet-donut span { color: var(--ink-muted); font-size: 9px; }
.fleet-legend { display: grid; grid-template-columns: 1fr 1fr; gap: 13px; }.fleet-legend span { display: flex; align-items: center; gap: 6px; color: var(--ink-muted); font-size: 9px; }.fleet-legend i { width: 6px; height: 6px; border-radius: 50%; }.fleet-legend b { margin-left: auto; color: var(--ink); }.green { background: #1cbf8b; }.orange { background: #f1a350; }.gray { background: #a5b3b7; }.red { background: #e35e6d; }
.fleet-stat { display: flex; justify-content: space-between; margin-top: 22px; padding-top: 16px; border-top: 1px solid var(--line); }.fleet-stat span { color: var(--ink-muted); font-size: 10px; }.fleet-stat strong { font: 650 14px/1 var(--font-display); }
.agv-content { display: grid; grid-template-columns: minmax(0, 1fr) 310px; gap: 15px; }.agv-cards { display: grid; grid-template-columns: repeat(2, 1fr); gap: 12px; }.agv-card { padding: 17px; color: var(--ink); border: 1px solid var(--line); border-radius: 13px; background: var(--panel); box-shadow: var(--shadow-card); text-align: left; cursor: pointer; transition: .2s ease; }.agv-card:hover, .agv-card.active { border-color: #78bdca; transform: translateY(-2px); }.agv-card.active { box-shadow: 0 0 0 2px rgba(50,164,185,.1); }.agv-card__top { display: flex; align-items: center; justify-content: space-between; }.agv-card__top > span { display: flex; align-items: center; gap: 6px; color: var(--cyan-700); font: 700 9px/1 var(--font-display); letter-spacing: .05em; }.agv-card__top svg { width: 16px; }.agv-card > strong { display: block; margin-top: 12px; font-size: 12px; }.battery-row { display: flex; justify-content: space-between; margin: 16px 0 7px; color: var(--ink-muted); font-size: 9px; }.battery-row b { color: var(--ink); }.agv-card footer { display: flex; justify-content: space-between; margin-top: 13px; color: var(--ink-faint); font-size: 8px; }.agv-card footer span { display: flex; align-items: center; gap: 4px; }.agv-card footer svg { width: 10px; }
.device-panel { position: sticky; top: 108px; align-self: start; padding: 20px; border: 1px solid var(--line); border-radius: var(--radius-lg); background: var(--panel); box-shadow: var(--shadow-card); }.device-panel header { display: flex; justify-content: space-between; align-items: flex-start; }.device-illustration { position: relative; display: grid; place-items: center; height: 135px; margin: 20px 0; overflow: hidden; color: #2bb4cc; border-radius: 12px; background: radial-gradient(circle, #dff2f2, #edf3f1); }.device-illustration > svg { width: 74px; filter: drop-shadow(0 12px 12px rgba(24,93,105,.18)); }.device-illustration span { position: absolute; bottom: 10px; display: flex; align-items: center; gap: 5px; color: #42727c; font: 700 7px/1 var(--font-display); letter-spacing: .1em; }.device-illustration i { width: 5px; height: 5px; border-radius: 50%; background: #2cbd89; }.device-panel dl { margin: 0; }.device-panel dl div { display: flex; justify-content: space-between; padding: 12px 0; border-bottom: 1px solid var(--line-soft); }.device-panel dt { display: flex; align-items: center; gap: 7px; color: var(--ink-muted); font-size: 9px; }.device-panel dt svg { width: 13px; }.device-panel dd { margin: 0; color: var(--ink); font: 600 10px/1 var(--font-display); }.device-panel > p { color: var(--ink-faint); font-size: 8px; }.device-actions { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; margin-top: 18px; }.device-actions button { width: 100%; }
.device-actions button { margin-left: 0; }.device-actions .delete-action { grid-column: 1 / -1; }.form-grid { display: grid; grid-template-columns: 1fr 1fr; gap: 0 16px; }.form-grid :deep(.el-input-number) { width: 100%; }.form-suffix { margin-left: 8px; color: var(--ink-muted); }
@media (max-width: 1080px) { .agv-content { grid-template-columns: 1fr; }.device-panel { position: static; }.agv-overview { grid-template-columns: 1fr; }.fleet-panel { display: none; } }
@media (max-width: 650px) { .agv-cards { grid-template-columns: 1fr; }.agv-map { height: 360px; } }
</style>
