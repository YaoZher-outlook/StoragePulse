import type {
  CreateTaskCommand,
  DashboardMetrics,
  DashboardSnapshot,
  InventoryItem,
  TimelineEvent,
  WarehouseTask,
} from '@/types/warehouse'
import { invalidateAuthSession, readAuthSession } from '@/utils/authSession'

export interface AuthSessionResponse {
  accessToken: string
  tokenType: 'Bearer' | string
  expiresIn: number
  username: string
  email?: string
  roles: string[]
}

export interface CurrentUserResponse {
  username: string
  email?: string
  roles: string[]
  expiresAt?: string
}

export interface RegisterCommand {
  username: string
  email: string
  password: string
  verificationCode: string
}

export interface VerificationCodeResponse {
  accepted: boolean
  expiresIn: number
  retryAfter: number
  delivery: 'SMTP' | 'DEVELOPMENT_LOG'
}

export interface AgvResource {
  id: number
  code: string
  name: string
  status: string
  gridX: number
  gridY: number
  batteryLevel: number
  enabled: boolean
  version?: number
  createdAt?: string
  updatedAt?: string
}

export interface AgvMutation {
  code: string
  name: string
  gridX: number
  gridY: number
  batteryLevel: number
  enabled: boolean
}

export interface ShelfResource {
  id: number
  code: string
  name: string
  zoneCode: string
  gridX: number
  gridY: number
  capacity: number
  enabled: boolean
  createdAt?: string
  updatedAt?: string
}

export interface ShelfMutation {
  code: string
  name: string
  zoneCode: string
  gridX: number
  gridY: number
  capacity: number
  enabled: boolean
}

export interface InventoryMutation {
  skuId: number
  quantity: number
}

export interface SkuResource {
  id: number
  code: string
  name: string
  category?: string
  unit?: string
}

const API_BASE = (import.meta.env.VITE_API_BASE_URL?.trim() || 'http://127.0.0.1:8080/api').replace(/\/$/, '')

export class ApiError extends Error {
  constructor(
    message: string,
    readonly status: number,
    readonly traceId?: string,
  ) {
    super(message)
    this.name = 'ApiError'
  }
}

type ApiEnvelope<T> = { data?: T; message?: string; traceId?: string } & Partial<T>

function token() {
  return readAuthSession().token
}

async function request<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers)
  headers.set('Accept', 'application/json')
  if (init.body) headers.set('Content-Type', 'application/json')
  if (token()) headers.set('Authorization', `Bearer ${token()}`)

  const response = await fetch(`${API_BASE}${path}`, { ...init, headers })
  const body = response.status === 204 ? undefined : await response.json().catch(() => undefined) as ApiEnvelope<T> | undefined
  if (!response.ok) {
    const isCredentialAttempt = path === '/auth/login' || path === '/auth/register'
    if (response.status === 401 && !isCredentialAttempt) invalidateAuthSession('unauthorized')
    throw new ApiError(body?.message ?? `请求失败 (${response.status})`, response.status, body?.traceId)
  }
  return (body && 'data' in body && body.data !== undefined ? body.data : body) as T
}

export const warehouseApi = {
  login: (username: string, password: string) => request<AuthSessionResponse>('/auth/login', {
    method: 'POST', body: JSON.stringify({ username, password }),
  }),
  currentUser: () => request<CurrentUserResponse>('/auth/me'),
  registration: {
    requestCode: (email: string) => request<VerificationCodeResponse>('/auth/register/code', {
      method: 'POST', body: JSON.stringify({ email }),
    }),
    register: (input: RegisterCommand) => request<AuthSessionResponse>('/auth/register', {
      method: 'POST', body: JSON.stringify(input),
    }),
  },
  snapshot: () => request<DashboardSnapshot>('/dashboard/snapshot'),
  agvs: {
    list: () => request<AgvResource[]>('/agvs'),
    create: (input: AgvMutation) => request<AgvResource>('/agvs', { method: 'POST', body: JSON.stringify(input) }),
    update: (id: string | number, input: AgvMutation) => request<AgvResource>(`/agvs/${encodeURIComponent(String(id))}`, { method: 'PUT', body: JSON.stringify(input) }),
    remove: (id: string) => request<void>(`/agvs/${encodeURIComponent(id)}`, { method: 'DELETE' }),
    recover: (id: string) => request<AgvResource>(`/agvs/${encodeURIComponent(id)}/recover`, { method: 'POST' }),
  },
  shelves: {
    list: () => request<ShelfResource[]>('/shelves'),
    create: (input: ShelfMutation) => request<ShelfResource>('/shelves', { method: 'POST', body: JSON.stringify(input) }),
    update: (id: string | number, input: ShelfMutation) => request<ShelfResource>(`/shelves/${encodeURIComponent(String(id))}`, { method: 'PUT', body: JSON.stringify(input) }),
    remove: (id: string) => request<void>(`/shelves/${encodeURIComponent(id)}`, { method: 'DELETE' }),
    inventory: (id: string | number) => request<InventoryItem[]>(`/shelves/${encodeURIComponent(String(id))}/inventory`),
    upsertInventory: (id: string | number, input: InventoryMutation) => request<InventoryItem>(`/shelves/${encodeURIComponent(String(id))}/inventory`, { method: 'PUT', body: JSON.stringify(input) }),
  },
  skus: { list: () => request<SkuResource[]>('/skus') },
  tasks: {
    list: () => request<WarehouseTask[]>('/tasks'),
    create: (input: CreateTaskCommand) => request<WarehouseTask>('/tasks', { method: 'POST', body: JSON.stringify(input) }),
    cancel: (id: string) => request<WarehouseTask>(`/tasks/${encodeURIComponent(id)}/cancel`, { method: 'POST' }),
  },
  demo: {
    orderBurst: () => request<{ created?: number }>('/demo/scenarios/order-burst', { method: 'POST' }),
    injectAgvFault: (agvId?: string) => request<{ accepted?: boolean; requeuedTaskId?: string }>('/demo/scenarios/agv-fault', { method: 'POST', body: JSON.stringify(agvId ? { agvId: Number(agvId) } : {}) }),
  },
  events: (limit = 200) => request<TimelineEvent[]>(`/events?limit=${Math.max(1, Math.min(500, Math.trunc(limit)))}`),
  metrics: () => request<DashboardMetrics>('/system/metrics'),
}
