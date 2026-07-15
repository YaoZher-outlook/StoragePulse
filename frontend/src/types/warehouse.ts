export type ConnectionStatus = 'idle' | 'connecting' | 'online' | 'reconnecting' | 'demo' | 'offline'
export type AgvStatus = 'IDLE' | 'TO_PICK' | 'PICKING' | 'TO_STATION' | 'FAULT' | 'OFFLINE'
export type TaskStatus = 'PENDING' | 'ASSIGNED' | 'RUNNING' | 'COMPLETED' | 'REQUEUED' | 'CANCELLED' | 'FAILED'
export type ShelfStatus = 'normal' | 'warning' | 'full'

export interface Agv {
  id: string
  backendId?: string
  name: string
  status: AgvStatus
  battery: number
  x: number
  z: number
  speed: number
  taskId?: string
  updatedAt: string
  enabled?: boolean
}

export interface WarehouseTask {
  id: string
  backendId?: string
  type: 'inbound' | 'outbound' | 'transfer' | 'inventory'
  origin: string
  destination: string
  priority: 'high' | 'medium' | 'low'
  status: TaskStatus
  progress: number
  agvId?: string
  createdAt: string
  quantity?: number
  shelfId?: string
  stationId?: string
  skuId?: string
  route?: Array<[number, number]>
}

export interface Shelf {
  id: string
  backendId?: string
  name?: string
  zone: string
  occupancy: number
  status: ShelfStatus
  temperature: number
  skuCount: number
  capacity?: number
  gridX?: number
  gridY?: number
  enabled?: boolean
}

export interface WarehouseStation {
  id: string
  code: string
  name: string
  gridX?: number
  gridY?: number
}

export interface Sku {
  id: string
  code: string
  name: string
  category?: string
  unit?: string
}

export interface InventoryItem {
  id: string
  shelfId: string
  skuId: string
  quantity: number
  reservedQuantity: number
  updatedAt?: string
}

export interface TimelineEvent {
  kind: 'TASK' | 'ALERT' | string
  eventType: string
  taskId?: string | number | null
  detail?: string | null
  traceId?: string | null
  occurredAt: string
}

export interface CreateTaskCommand {
  shelfId: string | number
  stationId: string | number
  skuId?: string | number
  quantity: number
  priority: number
}

export interface AlertEvent {
  id: string
  level: 'critical' | 'warning' | 'info'
  source: string
  message: string
  timestamp: string
  handled: boolean
}

export interface RealtimeEnvelope {
  eventId: string
  traceId?: string
  eventType: string
  aggregateId?: string
  sequence: number
  occurredAt: string
  payload: unknown
}

export interface DashboardMetrics {
  eventsPerMinute?: number
  throughput?: number
  kafkaRate?: number
  outboxBacklog?: number
  websocketConnections?: number
  dispatchLatencyMs?: number
  messagesPerSecond?: number
  totalMessages?: number
  deduplicatedAlerts?: number
  duplicateEvents?: number
  lastDispatchMillis?: number
  uptimeSeconds?: number
}

export interface DashboardSnapshot {
  agvs: Agv[]
  tasks: WarehouseTask[]
  shelves: Shelf[]
  alerts: AlertEvent[]
  stations?: WarehouseStation[]
  skus?: Sku[]
  inventory?: InventoryItem[]
  metrics?: DashboardMetrics
  snapshotAt?: string
}
