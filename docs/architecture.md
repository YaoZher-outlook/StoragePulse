# StoragePulse 架构说明

## 系统边界

StoragePulse 使用模块化单体承载业务，Redis 与 Kafka 作为独立中间件。它不是生产级仓储控制系统，不接入真实 PLC/AGV，也不实现全局多车时间窗优化。

```mermaid
flowchart LR
    V["Vue / TresJS"] -->|"REST"| B["Spring Boot"]
    B -->|"业务事务"| M["MySQL"]
    M --> O["Outbox Publisher"]
    O --> K["Kafka"]
    K --> D["Dispatch + A*"]
    K --> R["Redis Projection"]
    K --> W["STOMP Gateway"]
    D --> S["AGV Simulator"]
    S -->|"5 Hz telemetry"| K
    W --> V
```

## 数据职责

- MySQL：账号、仓库配置、库存、AGV、任务、告警、事件和 Outbox，是业务事实来源。
- Redis：AGV 最新坐标、最后在线时间、30 秒告警去重和演示指标，可从 MySQL 与后续遥测重建。
- Kafka：`storage.task-events.v1` 保存任务生命周期，`storage.telemetry.v1` 承接高频位置事件。
- WebSocket：只传增量；首次进入和重连后均通过 REST 拉取完整快照。

## 一致性与顺序

任务命令在一个 MySQL 事务中同时写业务表与 `outbox_event`。发布器发送 Kafka 后标记完成；重复发送由 `processed_event` 的消费者组与事件 ID 唯一约束消除。

同一任务按 `taskId` 分区，同一车辆遥测按 `agvId` 分区。遥测包含车辆级递增序号，Redis 与浏览器均忽略旧序号。

## 路径规划

仓库以整数网格建模，货架为不可通行节点，工作站与通道为可通行节点。调度器计算每辆空闲 AGV 到取货点的 A* 成本，选择成本最低者，再计算取货点到目标工作站的路线。下一节点被占用时车辆等待一个模拟周期；不实现全局时空预约。

## ER 图

完整字段、外键基数与事件表边界见 [数据库 ER 图](er.md)。`outbox_event` 与 `processed_event` 通过事件标识形成逻辑链路，但数据库中没有指向任务表的外键，避免将事件投递与某一种聚合类型耦合。

## 安全与运行

- 密码使用 BCrypt；REST 使用短期 JWT，STOMP 在 CONNECT Header 中携带 Bearer Token。
- `.env` 不入库，示例口令仅用于本机 demo profile。
- Actuator 仅公开 health 与必要指标，不开放环境变量和配置端点。
