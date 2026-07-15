<script setup lang="ts">
import { computed } from 'vue'
import type { ConnectionStatus } from '@/types/warehouse'

const props = defineProps<{ status: ConnectionStatus }>()
const copy = computed(() => ({
  idle: '待连接', connecting: '连接中', online: '实时在线', reconnecting: '正在重连', demo: '演示数据', offline: '已离线',
})[props.status])
</script>

<template>
  <span class="connection" :class="`connection--${status}`"><i />{{ copy }}</span>
</template>

<style scoped>
.connection { display: inline-flex; align-items: center; gap: 7px; padding: 7px 10px; border: 1px solid var(--line); border-radius: 999px; color: var(--ink-muted); background: var(--panel-soft); font-size: 11px; font-weight: 600; white-space: nowrap; }
.connection i { width: 7px; height: 7px; border-radius: 50%; background: #9aa9ae; }
.connection--online i, .connection--demo i { background: #36c98f; box-shadow: 0 0 9px #36c98f; animation: pulse 1.8s infinite; }
.connection--connecting i, .connection--reconnecting i { background: #ffad4d; animation: pulse .8s infinite; }
.connection--offline i { background: #eb6170; }
@keyframes pulse { 50% { opacity: .38; } }
</style>
