import { computed, reactive, ref } from 'vue'
import { defineStore } from 'pinia'
import { ApiError, warehouseApi } from '@/services/api'
import { WarehouseStompClient } from '@/services/stomp'
import type {
  Agv,
  AgvStatus,
  AlertEvent,
  ConnectionStatus,
  CreateTaskCommand,
  DashboardMetrics,
  DashboardSnapshot,
  RealtimeEnvelope,
  Shelf,
  Sku,
  TaskStatus,
  WarehouseTask,
  WarehouseStation,
} from '@/types/warehouse'

const now = () => new Date().toISOString()
const AGV_STATUSES: AgvStatus[] = ['IDLE', 'TO_PICK', 'PICKING', 'TO_STATION', 'FAULT', 'OFFLINE']
const TASK_STATUSES: TaskStatus[] = ['PENDING', 'ASSIGNED', 'RUNNING', 'COMPLETED', 'REQUEUED', 'CANCELLED', 'FAILED']
const activeAgvStatuses: AgvStatus[] = ['TO_PICK', 'PICKING', 'TO_STATION']
const activeTaskStatuses: TaskStatus[] = ['PENDING', 'ASSIGNED', 'RUNNING', 'REQUEUED']

function record(value: unknown): Record<string, unknown> {
  return value && typeof value === 'object' ? value as Record<string, unknown> : {}
}

function number(value: unknown, fallback = 0) {
  const parsed = Number(value)
  return Number.isFinite(parsed) ? parsed : fallback
}

function normalizeAgv(value: unknown, previous?: Agv): Agv {
  const raw = record(value)
  const statusText = String(raw.status ?? previous?.status ?? 'OFFLINE').toUpperCase() as AgvStatus
  const normalizedTaskId = raw.taskId === null ? undefined : String(raw.taskId ?? raw.currentTaskId ?? previous?.taskId ?? '') || undefined
  return {
    id: String(raw.code ?? previous?.id ?? raw.agvId ?? raw.id ?? ''),
    backendId: String(raw.agvId ?? raw.id ?? previous?.backendId ?? '') || undefined,
    name: String(raw.name ?? raw.displayName ?? previous?.name ?? raw.code ?? raw.agvId ?? 'AGV'),
    status: AGV_STATUSES.includes(statusText) ? statusText : 'OFFLINE',
    battery: number(raw.battery ?? raw.batteryPercent ?? raw.batteryLevel, previous?.battery ?? 0),
    x: number(raw.gridX ?? raw.x ?? raw.positionX, previous?.x ?? 0),
    z: number(raw.gridY ?? raw.y ?? raw.z ?? raw.positionY, previous?.z ?? 0),
    speed: number(raw.speed, previous?.speed ?? 0),
    taskId: ['IDLE', 'FAULT', 'OFFLINE'].includes(statusText) ? undefined : normalizedTaskId,
    updatedAt: String(raw.updatedAt ?? raw.occurredAt ?? previous?.updatedAt ?? now()),
    enabled: Boolean(raw.enabled ?? previous?.enabled ?? true),
  }
}

function normalizeTask(value: unknown, previous?: WarehouseTask): WarehouseTask {
  const raw = record(value)
  const statusText = String(raw.status ?? previous?.status ?? 'PENDING').toUpperCase() as TaskStatus
  const typeText = String(raw.type ?? previous?.type ?? 'transfer').toLowerCase() as WarehouseTask['type']
  const assignedAgvId = raw.assignedAgvId === null || raw.agvId === null ? undefined : String(raw.assignedAgvCode ?? raw.agvCode ?? raw.agvId ?? raw.assignedAgvId ?? previous?.agvId ?? '') || undefined
  let route = previous?.route
  if (raw.routeJson) {
    try {
      const plan = typeof raw.routeJson === 'string' ? JSON.parse(raw.routeJson) as { points?: Array<{ x: number; y: number }> } : record(raw.routeJson)
      if (Array.isArray(plan.points)) route = plan.points.map((point) => [number(point.x), number(point.y)])
    } catch { route = previous?.route }
  }
  return {
    id: String(raw.taskNo ?? previous?.id ?? raw.taskId ?? raw.id ?? ''),
    backendId: String(raw.taskId ?? raw.id ?? previous?.backendId ?? '') || undefined,
    type: ['inbound', 'outbound', 'transfer', 'inventory'].includes(typeText) ? typeText : 'transfer',
    origin: String(raw.origin ?? raw.sourceShelfCode ?? raw.sourceShelfId ?? previous?.origin ?? '—'),
    destination: String(raw.destination ?? raw.targetStationCode ?? raw.targetStationId ?? previous?.destination ?? '—'),
    priority: number(raw.priority, previous?.priority === 'high' ? 9 : previous?.priority === 'low' ? 2 : 5) >= 8 ? 'high' : number(raw.priority, 5) >= 4 ? 'medium' : 'low',
    status: TASK_STATUSES.includes(statusText) ? statusText : 'PENDING',
    progress: statusText === 'COMPLETED' ? 100 : number(raw.progress ?? raw.progressPercent, previous?.progress ?? 0),
    agvId: ['PENDING', 'REQUEUED', 'CANCELLED', 'FAILED', 'COMPLETED'].includes(statusText) ? undefined : assignedAgvId,
    createdAt: String(raw.createdAt ?? previous?.createdAt ?? now()),
    quantity: number(raw.quantity, previous?.quantity ?? 1),
    shelfId: String(raw.shelfId ?? previous?.shelfId ?? '') || undefined,
    stationId: String(raw.stationId ?? previous?.stationId ?? '') || undefined,
    skuId: String(raw.skuId ?? previous?.skuId ?? '') || undefined,
    route,
  }
}

function normalizeShelf(value: unknown, previous?: Shelf): Shelf {
  const raw = record(value)
  const occupancy = number(raw.occupancy ?? raw.occupancyPercent, previous?.occupancy ?? 0)
  const rawZone = String(raw.zoneCode ?? raw.zone ?? raw.zoneName ?? previous?.zone ?? '未分区')
  return {
    id: String(raw.code ?? previous?.id ?? raw.shelfId ?? raw.id ?? ''),
    backendId: String(raw.shelfId ?? raw.id ?? previous?.backendId ?? '') || undefined,
    name: String(raw.name ?? previous?.name ?? raw.code ?? '货架'),
    zone: /^[A-Z]$/i.test(rawZone) ? `${rawZone.toUpperCase()} 区` : rawZone,
    occupancy,
    status: occupancy > 92 ? 'full' : occupancy > 82 ? 'warning' : 'normal',
    temperature: number(raw.temperature, previous?.temperature ?? 22),
    skuCount: number(raw.skuCount ?? raw.inventoryCount, previous?.skuCount ?? 0),
    capacity: number(raw.capacity, previous?.capacity ?? 100),
    gridX: number(raw.gridX, previous?.gridX ?? 0),
    gridY: number(raw.gridY, previous?.gridY ?? 0),
    enabled: Boolean(raw.enabled ?? previous?.enabled ?? true),
  }
}

function normalizeAlert(value: unknown): AlertEvent {
  const raw = record(value)
  const level = String(raw.level ?? raw.severity ?? 'info').toLowerCase()
  return {
    id: String(raw.id ?? raw.alertId ?? crypto.randomUUID()),
    level: ['critical', 'high', 'fatal'].includes(level) ? 'critical' : ['warning', 'medium'].includes(level) ? 'warning' : 'info',
    source: String(raw.source ?? raw.agvId ?? raw.aggregateId ?? '系统'),
    message: String(raw.message ?? raw.title ?? '仓库状态发生变化'),
    timestamp: String(raw.timestamp ?? raw.occurredAt ?? raw.createdAt ?? now()),
    handled: Boolean(raw.handled ?? raw.acknowledged),
  }
}

const initialAgvs: Agv[] = Array.from({ length: 5 }, (_, index) => ({
  id: `AGV-${String(index + 1).padStart(2, '0')}`,
  name: `搬运机器人 ${String(index + 1).padStart(2, '0')}`,
  status: index === 4 ? 'IDLE' : index % 3 === 0 ? 'PICKING' : index % 3 === 1 ? 'TO_PICK' : 'TO_STATION',
  battery: 62 + ((index * 7) % 35),
  x: 2 + (index % 5) * 5,
  z: index < 5 ? 3 : 18,
  speed: index === 4 ? 0 : 1.2 + (index % 3) * 0.2,
  taskId: index < 4 ? `TASK-${2401 + index}` : undefined,
  updatedAt: now(),
  enabled: true,
}))

const initialTasks: WarehouseTask[] = Array.from({ length: 12 }, (_, index) => ({
  id: `TASK-${2401 + index}`,
  type: (['inbound', 'outbound', 'transfer', 'inventory'] as const)[index % 4]!,
  origin: `${String.fromCharCode(65 + (index % 4))}-${String((index % 6) + 1).padStart(2, '0')}`,
  destination: `${String.fromCharCode(68 - (index % 4))}-${String(((index + 3) % 6) + 1).padStart(2, '0')}`,
  priority: index < 2 ? 'high' : index < 7 ? 'medium' : 'low',
  status: index < 8 ? 'RUNNING' : index < 10 ? 'PENDING' : index === 10 ? 'COMPLETED' : 'FAILED',
  progress: index < 8 ? 18 + index * 9 : index === 10 ? 100 : 0,
  agvId: index < 8 ? initialAgvs[index]?.id : undefined,
  createdAt: new Date(Date.now() - index * 7 * 60_000).toISOString(),
}))

const initialShelves: Shelf[] = Array.from({ length: 24 }, (_, index) => {
  const occupancy = 38 + ((index * 13) % 61)
  return {
    id: `${String.fromCharCode(65 + Math.floor(index / 6))}-${String((index % 6) + 1).padStart(2, '0')}`,
    backendId: String(index + 1),
    zone: `${String.fromCharCode(65 + Math.floor(index / 6))} 区`,
    occupancy,
    status: occupancy > 92 ? 'full' : occupancy > 82 ? 'warning' : 'normal',
    temperature: 20.4 + (index % 5) * 0.3,
    skuCount: 18 + ((index * 11) % 70),
    capacity: 100,
    gridX: 6 + (index % 4) * 4,
    gridY: 3 + Math.floor(index / 4) * 3,
    name: `${String.fromCharCode(65 + Math.floor(index / 6))} 区货架 ${String((index % 6) + 1).padStart(2, '0')}`,
    enabled: true,
  }
})

export const useRealtimeStore = defineStore('realtime', () => {
  const connectionStatus = ref<ConnectionStatus>('idle')
  const backendAvailable = ref(false)
  const snapshotLoading = ref(false)
  const agvs = ref<Agv[]>(structuredClone(initialAgvs))
  const tasks = ref<WarehouseTask[]>(structuredClone(initialTasks))
  const shelves = ref<Shelf[]>(structuredClone(initialShelves))
  const alerts = ref<AlertEvent[]>([
    { id: 'ALERT-1028', level: 'warning', source: 'B-04', message: '库位占用率超过 90%', timestamp: now(), handled: false },
    { id: 'ALERT-1027', level: 'info', source: 'AGV-08', message: '车辆已进入取货路径', timestamp: new Date(Date.now() - 8 * 60_000).toISOString(), handled: true },
  ])
  const stations = ref<WarehouseStation[]>([
    { id: '1', code: 'ST-IN-01', name: '入库工作站', gridX: 1, gridY: 18 },
    { id: '2', code: 'ST-OUT-01', name: '出库工作站', gridX: 30, gridY: 18 },
  ])
  const skus = ref<Sku[]>([])
  const serverMetrics = reactive<DashboardMetrics>({})
  const eventsPerMinute = ref(184)
  const lastEventAt = ref(now())
  const lastSequenceByAggregate = new Map<string, number>()
  const processedEventIds = new Set<string>()
  let simulator: number | undefined
  let stomp: WarehouseStompClient | undefined
  let connectRequested = false

  const runningAgvs = computed(() => agvs.value.filter((agv) => activeAgvStatuses.includes(agv.status)).length)
  const activeTasks = computed(() => tasks.value.filter((task) => activeTaskStatuses.includes(task.status)).length)
  const averageOccupancy = computed(() => Math.round(shelves.value.reduce((sum, shelf) => sum + shelf.occupancy, 0) / Math.max(1, shelves.value.length)))
  const unhandledAlerts = computed(() => alerts.value.filter((alert) => !alert.handled).length)
  const throughput = computed(() => serverMetrics.throughput ?? 1260 + runningAgvs.value * 38)

  function decorateTaskPayload(value: unknown): Record<string, unknown> {
    const raw = record(value)
    return {
      ...raw,
      origin: raw.origin ?? shelves.value.find((item) => item.backendId === String(raw.shelfId))?.id,
      destination: raw.destination ?? stations.value.find((item) => item.id === String(raw.stationId))?.code,
      assignedAgvCode: raw.assignedAgvCode ?? agvs.value.find((item) => item.backendId === String(raw.assignedAgvId ?? raw.agvId))?.id,
    }
  }

  function applySnapshot(snapshot: DashboardSnapshot | unknown) {
    const raw = record(snapshot)
    const snapshotAgvs = Array.isArray(raw.agvs) ? raw.agvs : []
    const snapshotTasks = Array.isArray(raw.tasks) ? raw.tasks : []
    const snapshotShelves = Array.isArray(raw.shelves) ? raw.shelves : []
    const snapshotAlerts = Array.isArray(raw.alerts) ? raw.alerts : []
    const snapshotInventory = Array.isArray(raw.inventory) ? raw.inventory : []
    const agvCodeById = new Map(snapshotAgvs.map((item) => { const value = record(item); return [String(value.id), String(value.code ?? value.id)] }))
    const shelfCodeById = new Map(snapshotShelves.map((item) => { const value = record(item); return [String(value.id), String(value.code ?? value.id)] }))
    const rawStations = Array.isArray(raw.stations) ? raw.stations : []
    const stationCodeById = new Map(rawStations.map((item) => { const value = record(item); return [String(value.id), String(value.code ?? value.id)] }))
    if (Array.isArray(raw.agvs)) agvs.value = snapshotAgvs.map((item) => normalizeAgv(item))
    if (Array.isArray(raw.tasks)) tasks.value = snapshotTasks.map((item) => {
      const value = record(item)
      return normalizeTask({
        ...value,
        origin: shelfCodeById.get(String(value.shelfId)) ?? value.shelfId,
        destination: stationCodeById.get(String(value.stationId)) ?? value.stationId,
        assignedAgvCode: agvCodeById.get(String(value.assignedAgvId)),
      })
    })
    if (Array.isArray(raw.shelves)) shelves.value = snapshotShelves.map((item) => {
      const shelfRaw = record(item)
      const backendId = String(shelfRaw.id ?? '')
      const inventory = snapshotInventory.filter((entry) => String(record(entry).shelfId ?? '') === backendId)
      const quantity = inventory.reduce((sum, entry) => sum + number(record(entry).quantity), 0)
      const capacity = Math.max(1, number(shelfRaw.capacity, 100))
      return normalizeShelf({ ...shelfRaw, occupancy: Math.min(100, Math.round(quantity / capacity * 100)), skuCount: inventory.length })
    })
    if (Array.isArray(raw.alerts)) alerts.value = snapshotAlerts.map(normalizeAlert)
    if (Array.isArray(raw.stations)) stations.value = rawStations.map((item) => { const value = record(item); return { id: String(value.id), code: String(value.code), name: String(value.name), gridX: number(value.gridX), gridY: number(value.gridY) } })
    if (Array.isArray(raw.skus)) skus.value = raw.skus.map((item) => { const value = record(item); return { id: String(value.id), code: String(value.code), name: String(value.name) } })
    if (raw.metrics) {
      const metrics = record(raw.metrics)
      Object.assign(serverMetrics, metrics)
      eventsPerMinute.value = number(metrics.eventsPerMinute, number(metrics.messagesPerSecond, 0) * 60)
    }
    lastEventAt.value = String(raw.snapshotAt ?? raw.serverTime ?? now())
    // 快照是新的事实基线；随后只接受该基线之后递增的增量事件。
    lastSequenceByAggregate.clear()
    processedEventIds.clear()
  }

  async function refreshSnapshot() {
    snapshotLoading.value = true
    try {
      const snapshot = await warehouseApi.snapshot()
      applySnapshot(snapshot)
      backendAvailable.value = true
      stopSimulation()
      return true
    } catch (error) {
      backendAvailable.value = false
      if (error instanceof ApiError && [401, 403].includes(error.status)) {
        localStorage.removeItem('storagepulse.token')
        localStorage.removeItem('storagepulse.user')
        window.dispatchEvent(new CustomEvent('storagepulse:unauthorized'))
        throw error
      }
      if (!(error instanceof TypeError)) console.warn('[REST] snapshot refresh failed', error)
      return false
    } finally {
      snapshotLoading.value = false
    }
  }

  function eventDomain(eventType: string) {
    if (eventType.includes('TASK')) return 'TASK'
    if (eventType.includes('ALERT')) return 'ALERT'
    if (eventType.includes('METRIC')) return 'METRIC'
    return 'AGV'
  }

  function ingest(envelope: RealtimeEnvelope) {
    if (processedEventIds.has(envelope.eventId)) return false
    const payload = record(envelope.payload)
    const aggregateId = envelope.aggregateId ?? String(payload.agvId ?? payload.taskId ?? payload.id ?? 'global')
    const sequenceKey = `${eventDomain(envelope.eventType)}:${aggregateId}`
    const lastSequence = lastSequenceByAggregate.get(sequenceKey) ?? -1
    if (envelope.sequence <= lastSequence) return false
    lastSequenceByAggregate.set(sequenceKey, envelope.sequence)
    processedEventIds.add(envelope.eventId)
    if (processedEventIds.size > 1_000) processedEventIds.delete(processedEventIds.values().next().value!)
    lastEventAt.value = envelope.occurredAt

    if (envelope.eventType.includes('TASK')) {
      const nextPayload = payload.task ?? payload
      const nextRaw = decorateTaskPayload(nextPayload)
      const backendId = String(nextRaw.taskId ?? nextRaw.id ?? aggregateId)
      const index = tasks.value.findIndex((task) => task.backendId === backendId || task.id === String(nextRaw.taskNo ?? ''))
      const next = normalizeTask({ ...nextRaw, id: backendId }, index >= 0 ? tasks.value[index] : undefined)
      index >= 0 ? (tasks.value[index] = next) : tasks.value.unshift(next)
    } else if (envelope.eventType.includes('ALERT')) {
      const alert = normalizeAlert({ ...payload, aggregateId, occurredAt: envelope.occurredAt })
      const index = alerts.value.findIndex((item) => item.id === alert.id)
      index >= 0 ? (alerts.value[index] = alert) : alerts.value.unshift(alert)
      if (String(payload.alertType).toUpperCase() === 'AGV_FAULT') {
        const agv = agvs.value.find((item) => item.backendId === String(payload.agvId))
        if (agv) { agv.status = 'FAULT'; agv.speed = 0; agv.taskId = undefined }
      }
    } else if (envelope.eventType.includes('METRIC')) {
      Object.assign(serverMetrics, payload)
      eventsPerMinute.value = number(payload.eventsPerMinute, number(payload.messagesPerSecond, number(payload.kafkaRate, eventsPerMinute.value / 60)) * 60)
    } else {
      const nextPayload = payload.agv ?? payload
      const nextRaw = record(nextPayload)
      const backendId = String(nextRaw.agvId ?? nextRaw.id ?? aggregateId)
      const index = agvs.value.findIndex((agv) => agv.backendId === backendId || agv.id === String(nextRaw.code ?? ''))
      const next = normalizeAgv({ ...nextRaw, id: backendId, occurredAt: envelope.occurredAt }, index >= 0 ? agvs.value[index] : undefined)
      index >= 0 ? (agvs.value[index] = next) : agvs.value.push(next)
    }
    return true
  }

  function simulateTick() {
    const time = Date.now() / 1_000
    agvs.value.forEach((agv, index) => {
      if (!activeAgvStatuses.includes(agv.status)) return
      const lane = index < 5 ? 3 : 18
      agv.x = 15.5 + Math.sin(time * (0.14 + index * 0.004) + index) * 13.5
      agv.z = lane + Math.cos(time * 0.22 + index) * 0.5
      agv.battery = Math.max(18, agv.battery - 0.012)
      agv.updatedAt = now()
    })
    tasks.value.forEach((task) => {
      if (task.status === 'RUNNING') task.progress = Math.min(99, task.progress + 0.18)
    })
    eventsPerMinute.value = 170 + Math.round(Math.random() * 35)
    lastEventAt.value = now()
  }

  function startSimulation() {
    stopSimulation()
    connectionStatus.value = 'demo'
    simulator = window.setInterval(simulateTick, 350)
  }

  function stopSimulation() {
    if (simulator) window.clearInterval(simulator)
    simulator = undefined
  }

  function connect() {
    if (connectRequested) return
    connectRequested = true
    const sessionToken = localStorage.getItem('storagepulse.token') ?? ''
    const url = import.meta.env.VITE_WS_URL?.trim()
    if (!url || sessionToken.startsWith('demo-')) {
      startSimulation()
      return
    }
    connectionStatus.value = 'connecting'
    let initialSnapshotLoaded = false
    let firstBrokerConnection = true
    void refreshSnapshot()
      .then((loaded) => {
        initialSnapshotLoaded = loaded
        if (!loaded) startSimulation()
        if (!connectRequested) return
        stomp = new WarehouseStompClient({
          onStatus: (status) => (connectionStatus.value = status),
          onEvent: ingest,
          // 首次连接复用刚完成的基线；之后每次指数退避重连都先恢复快照。
          onConnected: async () => {
            if (firstBrokerConnection && initialSnapshotLoaded) { firstBrokerConnection = false; return }
            firstBrokerConnection = false
            await refreshSnapshot()
          },
        })
        stomp.connect(url, sessionToken || undefined)
      })
      .catch((error) => console.warn('[REST] authentication stopped realtime startup', error))
  }

  function disconnect() {
    connectRequested = false
    stopSimulation()
    stomp?.disconnect()
    stomp = undefined
    connectionStatus.value = 'offline'
  }

  function localCreateTask(input: CreateTaskCommand) {
    const shelf = shelves.value.find((item) => item.backendId === String(input.shelfId))
    const station = stations.value.find((item) => item.id === String(input.stationId))
    const task: WarehouseTask = { id: `TASK-${Math.floor(3000 + Math.random() * 6000)}`, type: 'transfer', origin: shelf?.id ?? String(input.shelfId), destination: station?.code ?? String(input.stationId), priority: input.priority >= 8 ? 'high' : input.priority >= 4 ? 'medium' : 'low', status: 'PENDING', progress: 0, createdAt: now(), quantity: input.quantity, shelfId: String(input.shelfId), stationId: String(input.stationId), skuId: input.skuId ? String(input.skuId) : undefined }
    tasks.value.unshift(task)
    return task
  }

  async function createTask(input: CreateTaskCommand) {
    if (connectionStatus.value === 'demo') return localCreateTask(input)
    try {
      const task = normalizeTask(decorateTaskPayload(await warehouseApi.tasks.create(input)))
      if (!tasks.value.some((item) => item.id === task.id)) tasks.value.unshift(task)
      return task
    } catch (error) {
      if (error instanceof ApiError) throw error
      return localCreateTask(input)
    }
  }

  async function cancelTask(id: string) {
    const task = tasks.value.find((item) => item.id === id)
    if (!task) return
    if (connectionStatus.value === 'demo') { task.status = 'CANCELLED'; return task }
    const updated = normalizeTask(await warehouseApi.tasks.cancel(task.backendId ?? id), task)
    Object.assign(task, updated)
    return task
  }

  function dispatchTask(taskId: string, agvId: string) {
    const task = tasks.value.find((item) => item.id === taskId)
    if (!task) return
    task.agvId = agvId
    task.status = 'ASSIGNED'
  }

  async function injectAgvFault(agvId?: string) {
    let selectedId = agvId
    if (connectionStatus.value !== 'demo') {
      try { await warehouseApi.demo.injectAgvFault(agvs.value.find((item) => item.id === agvId)?.backendId ?? agvId) }
      catch (error) { if (error instanceof ApiError) throw error }
    }
    const agv = agvs.value.find((item) => item.id === selectedId) ?? agvs.value.find((item) => activeAgvStatuses.includes(item.status))
    if (!agv) return
    agv.status = 'FAULT'; agv.speed = 0
    const task = tasks.value.find((item) => item.id === agv.taskId)
    if (task) { task.status = 'REQUEUED'; task.agvId = undefined }
    alerts.value.unshift({ id: `ALERT-${Date.now()}`, level: 'critical', source: agv.id, message: 'AGV 故障，关联任务已重新排队', timestamp: now(), handled: false })
    return agv
  }

  async function recoverAgv(id: string) {
    const agv = agvs.value.find((item) => item.id === id)
    if (!agv) return
    if (connectionStatus.value !== 'demo') Object.assign(agv, normalizeAgv(await warehouseApi.agvs.recover(agv.backendId ?? id), agv))
    else agv.status = 'IDLE'
    return agv
  }

  async function triggerOrderBurst() {
    if (connectionStatus.value !== 'demo') {
      try { return await warehouseApi.demo.orderBurst() }
      catch (error) { if (error instanceof ApiError) throw error }
    }
    for (let index = 0; index < 12; index += 1) localCreateTask({ shelfId: shelves.value[index % shelves.value.length]?.backendId ?? String(index + 1), stationId: stations.value[0]?.id ?? '1', quantity: 1, priority: index < 3 ? 9 : 5 })
    eventsPerMinute.value += 120
    return { created: 12 }
  }

  function handleAlert(id: string) {
    const alert = alerts.value.find((item) => item.id === id)
    if (alert) alert.handled = true
  }

  return {
    connectionStatus, backendAvailable, snapshotLoading, agvs, tasks, shelves, alerts, stations, skus, serverMetrics,
    eventsPerMinute, lastEventAt, runningAgvs, activeTasks, averageOccupancy, unhandledAlerts, throughput,
    ingest, applySnapshot, refreshSnapshot, connect, disconnect, startSimulation, stopSimulation,
    createTask, cancelTask, dispatchTask, injectAgvFault, recoverAgv, triggerOrderBurst, handleAlert,
  }
})
