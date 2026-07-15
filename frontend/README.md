# StoragePulse Frontend

智慧仓储数字孪生演示前端。技术栈：Vue 3、TypeScript、Vite、Pinia、Vue Router、Element Plus、TresJS / Three.js、GSAP、STOMP。

```bash
pnpm install
pnpm dev
pnpm test
pnpm build
```

默认不配置 `VITE_WS_URL` 时使用内置实时模拟器，适合无后端展示。复制 `.env.example` 为 `.env.local` 并设置 WebSocket 地址即可连接 STOMP 服务。

演示登录：`admin / StoragePulse@2026`（前端演示模式也接受任意非空用户名和至少 4 位密码）。

访问 `/capture` 可进入 48 帧序列捕获工作台，拖动进度并导出当前 PNG。若配置了真实 WebP 序列则导出真实帧，否则导出程序化 fallback。
