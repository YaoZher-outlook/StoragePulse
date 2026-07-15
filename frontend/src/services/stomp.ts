import { Client, ReconnectionTimeMode, type IMessage, type StompSubscription } from '@stomp/stompjs'
import type { RealtimeEnvelope } from '@/types/warehouse'

export interface StompHooks {
  onStatus: (status: 'connecting' | 'online' | 'reconnecting' | 'offline') => void
  onEvent: (event: RealtimeEnvelope) => void
  onConnected?: () => void | Promise<void>
}

export class WarehouseStompClient {
  private client: Client | null = null
  private subscriptions: StompSubscription[] = []
  private reconnecting = false

  constructor(private readonly hooks: StompHooks) {}

  connect(url: string, token?: string) {
    if (this.client?.active) return
    this.hooks.onStatus(this.reconnecting ? 'reconnecting' : 'connecting')

    this.client = new Client({
      brokerURL: url,
      connectHeaders: token ? { Authorization: `Bearer ${token}` } : {},
      reconnectDelay: 1_000,
      reconnectTimeMode: ReconnectionTimeMode.EXPONENTIAL,
      maxReconnectDelay: 30_000,
      heartbeatIncoming: 10_000,
      heartbeatOutgoing: 10_000,
      connectionTimeout: 5_000,
      debug: import.meta.env.DEV ? (message) => console.debug('[STOMP]', message) : () => undefined,
      onConnect: () => {
        this.reconnecting = false
        this.hooks.onStatus('online')
        this.subscriptions.forEach((subscription) => subscription.unsubscribe())
        this.subscriptions = []
        // 先完成重连快照，再订阅增量，避免“新事件先到、旧快照后盖”的竞态。
        void Promise.resolve(this.hooks.onConnected?.())
          .then(() => ['/topic/telemetry', '/topic/tasks', '/topic/alerts', '/topic/metrics'].forEach((topic) => this.subscribe(topic)))
          .catch((error) => {
            console.warn('[STOMP] snapshot recovery failed, subscriptions paused', error)
            this.hooks.onStatus('offline')
            void this.client?.deactivate()
          })
      },
      onStompError: (frame) => {
        console.warn('[STOMP] broker error', frame.headers.message)
        this.reconnecting = true
        this.hooks.onStatus('reconnecting')
      },
      onWebSocketClose: () => {
        if (this.client?.active) {
          this.reconnecting = true
          this.hooks.onStatus('reconnecting')
        } else {
          this.hooks.onStatus('offline')
        }
      },
    })
    this.client.activate()
  }

  private subscribe(destination: string) {
    if (!this.client?.connected) return
    this.subscriptions.push(
      this.client.subscribe(destination, (message: IMessage) => {
        try {
          const raw = JSON.parse(message.body) as Record<string, unknown>
          const isEnvelope = Boolean(raw.eventId && raw.eventType && Number.isFinite(Number(raw.sequence)) && raw.occurredAt)
          // 当前后端 telemetry/tasks 使用标准信封；alerts/metrics 为直推对象，统一包装后再进入同一顺序守卫。
          const envelope: RealtimeEnvelope = isEnvelope ? raw as unknown as RealtimeEnvelope : {
            eventId: String(raw.id ?? message.headers['message-id'] ?? crypto.randomUUID()),
            eventType: destination.endsWith('/alerts') ? 'ALERT_UPDATED' : 'METRICS_UPDATED',
            aggregateId: String(raw.id ?? 'global'),
            sequence: Number(raw.version ?? Date.now()),
            occurredAt: String(raw.occurredAt ?? raw.createdAt ?? new Date().toISOString()),
            payload: raw,
          }
          this.hooks.onEvent(envelope)
        } catch (error) {
          console.warn(`[STOMP] ignored malformed message from ${destination}`, error)
        }
      }),
    )
  }

  publish(destination: string, body: object) {
    if (!this.client?.connected) return false
    this.client.publish({ destination, body: JSON.stringify(body) })
    return true
  }

  disconnect() {
    this.subscriptions.forEach((subscription) => subscription.unsubscribe())
    this.subscriptions = []
    this.client?.deactivate()
    this.client = null
    this.reconnecting = false
  }
}
