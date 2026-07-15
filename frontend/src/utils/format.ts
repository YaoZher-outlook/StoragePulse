import type { AgvStatus, TaskStatus } from '@/types/warehouse'

export const taskTypeLabel = { inbound: '入库', outbound: '出库', transfer: '移库', inventory: '盘点' } as const
export const taskStatusLabel: Record<TaskStatus, string> = {
  PENDING: '待分配', ASSIGNED: '已分配', RUNNING: '执行中', COMPLETED: '已完成',
  REQUEUED: '重新排队', CANCELLED: '已取消', FAILED: '失败',
}
export const agvStatusLabel: Record<AgvStatus, string> = {
  IDLE: '空闲', TO_PICK: '前往取货', PICKING: '取货中', TO_STATION: '前往工作站', FAULT: '故障', OFFLINE: '离线',
}

export function formatTime(value: string, withDate = false) {
  const date = new Date(value)
  return withDate
    ? date.toLocaleString('zh-CN', { hour12: false })
    : date.toLocaleTimeString('zh-CN', { hour: '2-digit', minute: '2-digit', second: '2-digit', hour12: false })
}

export function statusTag(status: TaskStatus | AgvStatus) {
  if (['TO_PICK', 'PICKING', 'TO_STATION', 'RUNNING', 'COMPLETED'].includes(status)) return 'success'
  if (['FAULT', 'FAILED'].includes(status)) return 'danger'
  if (['PENDING', 'ASSIGNED', 'REQUEUED'].includes(status)) return 'warning'
  return 'info'
}
