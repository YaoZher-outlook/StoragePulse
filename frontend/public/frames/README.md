# Scroll-frame sequence placeholder

若要替换 Landing 页的程序化切帧效果：

1. 执行 `pnpm capture:frames`；
2. 脚本启动本地 Vite，访问 `/capture?capture=1&frame=1..48`；
3. 系统 Edge 截取同一 TresJS 场景，Sharp 输出 `0001.webp` 至 `0048.webp`；
4. 每帧为 1600×900、WebP quality 75，总量超过 12 MiB 时脚本失败；
5. `FrameSequence.vue` 默认从 `/frames/` 读取，也可用 `VITE_FRAME_BASE_URL` 覆盖。

未配置图片序列时使用轻量程序化画面，不影响演示。
