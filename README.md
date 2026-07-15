# StoragePulse

StoragePulse 是一个面向课程答辩的 3D 智慧仓储实时调度平台。它将搬运任务、A* 路径规划、AGV 服务端模拟、Kafka 事件流、Redis 实时投影、WebSocket 多端同步和 MySQL 审计记录串成一条可现场验证的业务闭环。

## 主要能力

- 程序化 3D 仓库、24 组货架、2 个工作站和 5 辆 AGV
- 最近空闲车辆选择、A* 路径规划和故障自动改派
- 任务、AGV、货架、库存的登录后管理页面
- Kafka Outbox 事件发布、消费幂等和失败重试
- Redis 最新状态、在线时间与重复告警抑制
- WebSocket/STOMP 实时遥测、任务、告警和技术指标
- 48 帧 1600×900 WebP 滚动叙事、弹簧惯性切帧与相邻帧混合
- 图片序列到实时 3D 的沉浸式衔接，并为 `prefers-reduced-motion` 提供低动态降级

## 目录

```text
frontend/   Vue 3、TresJS、Three.js、Pinia
backend/    Spring Boot 模块化单体
infra/      Redis/Kafka Compose 与 MySQL 初始化模板
scripts/    Windows 启动、自检、停止和数据重置脚本
docs/       架构、接口和答辩演示文档
```

## 本机要求

- Java 21、Maven 3.9+
- Node.js 22+、pnpm
- MySQL 8.4，当前开发端口为 `43306`
- Docker Desktop，用于 Redis 和 Kafka

## 首次启动

```powershell
.\scripts\bootstrap-db.ps1
.\scripts\start-demo.ps1
```

`bootstrap-db.ps1` 会在创建或更新数据库用户后，将当前连接参数写入 `.env`。首次安装也可以显式执行：

```powershell
pnpm install --frozen-lockfile
.\scripts\start-demo.ps1
```

打开 <http://127.0.0.1:5173>，演示账号：

```text
admin
StoragePulse@2026
```

运行环境自检：

```powershell
.\scripts\demo-check.ps1
```

停止项目：

```powershell
# 先在 start-demo 终端按 Ctrl+C，停止前后端
.\scripts\stop-demo.ps1
```

更多说明见 [架构文档](docs/architecture.md)、[数据库 ER 图](docs/er.md)、[接口约定](docs/api.md)和[答辩演示脚本](docs/demo.md)。

## 开发命令

所有 Node.js 依赖都由项目根目录的唯一 pnpm workspace 与 `pnpm-lock.yaml` 管理，不要在 `frontend` 内运行 `npm install` 或生成第二份锁文件。

```powershell
pnpm install --frozen-lockfile
pnpm dev
pnpm test
pnpm build
```

重新生成首页切帧时，先完成前端构建，再运行根命令：

```powershell
pnpm build:frontend
pnpm capture:frames
```

该命令在 `frontend/public/frames` 生成 48 张 1600×900 WebP，并校验总大小不超过 12 MB；生成帧默认不提交。

## 依赖目录安全清理

停止开发服务并确认路径位于本项目后，可删除依赖缓存再按锁文件恢复。不要删除 `.env`、`frontend/public/frames/README.md` 或任何源码目录。

```powershell
$targets = @(
  ".\node_modules",
  ".\frontend\node_modules",
  ".\.pnpm-store",
  ".\frontend\.pnpm-store"
)
$targets | Where-Object { Test-Path -LiteralPath $_ } | Resolve-Path
# 核对上面的绝对路径后，再逐项执行：
$targets | Where-Object { Test-Path -LiteralPath $_ } | Remove-Item -Recurse -Force
pnpm install --frozen-lockfile
```

不要提交 `.env`、日志、数据库口令或生成后的大体积切帧资源。
