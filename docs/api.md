# REST 与实时接口

## REST

| 方法 | 路径 | 用途 |
|---|---|---|
| POST | `/api/auth/login` | 登录并获得 JWT |
| GET | `/api/dashboard/snapshot` | 仓库、AGV、任务、告警完整快照 |
| GET/POST/PUT/DELETE | `/api/agvs` | AGV 管理 |
| POST | `/api/agvs/{id}/recover` | 恢复故障车辆 |
| GET/POST/PUT/DELETE | `/api/shelves` | 货架与库存管理 |
| GET/POST | `/api/tasks` | 查询或创建调度任务 |
| POST | `/api/tasks/{id}/cancel` | 取消可取消任务 |
| POST | `/api/demo/scenarios/order-burst` | 创建演示任务风暴 |
| POST | `/api/demo/scenarios/agv-fault` | 注入 AGV 故障 |
| GET | `/api/events` | 查询任务与告警时间线 |
| GET | `/api/system/metrics` | 获取技术透视指标 |

验证失败返回 400，非法状态迁移或被占用资源删除返回 409。错误响应包含 `traceId`，便于和日志、事件链路关联。

## WebSocket/STOMP

- 握手：`/ws`
- 订阅：`/topic/telemetry`、`/topic/tasks`、`/topic/alerts`、`/topic/metrics`
- 鉴权：STOMP CONNECT Header `Authorization: Bearer <token>`
- 重连：1、2、5、10 秒退避；重连成功后先刷新 REST 快照。

## 事件信封

```json
{
  "eventId": "9da6c48e-5905-43e8-b31b-f9facd79722b",
  "traceId": "f8d3e857-6f89-480d-9735-cf89c792e057",
  "eventType": "TASK_ASSIGNED",
  "aggregateId": "42",
  "sequence": 12,
  "occurredAt": "2026-07-14T10:00:00Z",
  "payload": {}
}
```

