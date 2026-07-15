# StoragePulse 数据库 ER 图

本图对应 `backend/src/main/resources/db/migration/V1__schema_and_demo_data.sql`，聚焦外键、唯一键和主要业务字段，省略部分审计时间字段。

```mermaid
erDiagram
    SHELF ||--o{ INVENTORY : stores
    SKU ||--o{ INVENTORY : identifies
    SHELF ||--o{ DISPATCH_TASK : sources
    WAREHOUSE_STATION ||--o{ DISPATCH_TASK : receives
    SKU o|--o{ DISPATCH_TASK : requests
    AGV o|--o{ DISPATCH_TASK : executes
    DISPATCH_TASK ||--o{ TASK_EVENT : records
    AGV o|--o{ ALERT : raises
    DISPATCH_TASK o|--o{ ALERT : concerns

    SYS_USER {
        bigint id PK
        varchar username UK
        varchar password_hash
        varchar role
        boolean enabled
        datetime created_at
    }

    WAREHOUSE_STATION {
        bigint id PK
        varchar code UK
        varchar name
        varchar station_type
        int grid_x
        int grid_y
    }

    SHELF {
        bigint id PK
        varchar code UK
        varchar name
        varchar zone_code
        int grid_x
        int grid_y
        int capacity
        boolean enabled
    }

    SKU {
        bigint id PK
        varchar code UK
        varchar name
        varchar category
        varchar unit
    }

    INVENTORY {
        bigint id PK
        bigint shelf_id FK
        bigint sku_id FK
        int quantity
        int reserved_quantity
        datetime updated_at
    }

    AGV {
        bigint id PK
        varchar code UK
        varchar name
        varchar status
        int grid_x
        int grid_y
        int battery_level
        boolean enabled
        bigint version
    }

    DISPATCH_TASK {
        bigint id PK
        varchar task_no UK
        bigint shelf_id FK
        bigint station_id FK
        bigint sku_id FK
        bigint assigned_agv_id FK
        int quantity
        int priority
        varchar status
        json route_json
        varchar trace_id
        datetime created_at
        datetime completed_at
    }

    TASK_EVENT {
        bigint id PK
        bigint task_id FK
        varchar event_type
        json detail_json
        varchar trace_id
        datetime occurred_at
    }

    ALERT {
        bigint id PK
        bigint agv_id FK
        bigint task_id FK
        varchar alert_type
        varchar severity
        varchar message
        varchar status
        varchar trace_id
        datetime resolved_at
    }

    OUTBOX_EVENT {
        bigint id PK
        varchar event_id UK
        varchar topic
        varchar event_key
        varchar event_type
        json payload_json
        varchar status
        int attempts
        datetime next_attempt_at
        datetime published_at
    }

    PROCESSED_EVENT {
        bigint id PK
        varchar consumer_group
        varchar event_id
        datetime processed_at
    }
```

## 约束说明

- `inventory` 以 `(shelf_id, sku_id)` 作为组合唯一键，避免同一货架重复建立同一 SKU 的库存行。
- `dispatch_task.sku_id` 与 `assigned_agv_id` 可为空，分别支持不指定 SKU 的搬运任务和尚未分派车辆的任务。
- `alert.agv_id` 与 `task_id` 均可为空，告警可以只关联车辆、只关联任务或表达系统级问题。
- `processed_event` 以 `(consumer_group, event_id)` 作为组合唯一键，实现不同消费者组内的消息幂等。
- `outbox_event` 和 `processed_event` 不声明业务外键；它们通过 `event_id`、`event_key`、`trace_id` 与载荷形成事件链路，使 Outbox 可承载不同聚合类型。
- Redis 保存可重建的实时投影，Kafka 保存事件流，两者不属于 MySQL ER 模型。
