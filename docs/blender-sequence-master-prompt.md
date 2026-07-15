# StoragePulse Blender 帧序列工程：一键开发提示词

下面整段内容可以直接复制给 Trae、Codex 或其他能够操作本地工程的编码代理。它的目标不是只生成一段 Blender 脚本，而是从零建立可复现的建模、镜头、渲染、压缩、校验和前端接入工程。

> 建议环境：Blender 4.5 LTS、EEVEE Next、Node.js 24。Blender 官方支持通过 `--background` 配合 `--python`、`-f`、`-a` 做后台自动化渲染；命令行参数按从左到右顺序执行，因此渲染参数必须放在最终渲染命令之前。
>
> 当前电脑尚未检测到 `blender.exe`。执行这篇提示词时，编码代理应先完成全部工程文件；如果仍未安装 Blender，应明确停止在“待渲染”状态，不能伪造输出。

---

```text
你是一名资深 Blender Python、工业数字孪生视觉、Vue 图形性能和 Windows 自动化工程师。请在现有 StoragePulse 单仓库中，从零建立一套可复现的“Blender 程序化智慧仓库帧序列”工程，并将它安全接入现有 Vue 首页。

项目根目录：
E:\Projects\Web\summerVacInternship\StoragePulse

一、最终目标

使用 Blender Python 从 factory startup 空场景程序化生成一个具有电影感的虚构智慧仓库，默认渲染为 96 帧，支持切换为 120 帧。生成的帧用于 Vue 首页滚轮叙事：滚动时逐帧展示，滚轮停止后沿最后方向凭余速继续滑行 2～5 个真实帧，再自然停止。

画面要像高端工业数字孪生宣传片，不像卡通玩具，也不是脏旧写实厂房。不得引入付费模型、外部贴图、航拍、校园模型或不可复现的手工步骤。

必须形成完整流水线：

配置 JSON
→ Blender Python 程序化建模
→ 镜头和业务动画
→ 保存 .blend
→ 五帧低清预览
→ 后台断点渲染 PNG 母版
→ Sharp 转换 WebP
→ 生成 poster 和 manifest
→ 体积与缺帧校验
→ Vue 帧播放器接入
→ 单元测试与 Playwright 惯性验收

二、不可违反的边界

1. 不修改 backend、Redis、Kafka、MySQL、REST、WebSocket 和现有业务接口。
2. 不删除或覆盖现有帧；新素材先输出到 frontend/public/frames/blender。
3. 不依赖浏览器 CaptureView 截图来生成正式序列。
4. Blender 不存在时不要下载软件、不要生成假图片、不要声称已经渲染成功。
5. 目标版本为 Blender 4.5 LTS，渲染引擎优先使用 BLENDER_EEVEE_NEXT。
6. 禁用 Blender Motion Blur、前端双帧交叉混合、CSS blur 和 Canvas 动态模糊。
7. 每次只显示一张真实整数帧，不生成所谓“插针帧”。
8. 所有随机内容使用固定种子，重复构建结果必须一致。
9. PowerShell 脚本兼容 Windows PowerShell 5.1，正确处理带空格路径，并检查每次外部命令的退出码。
10. 保留用户现有修改，不执行 git reset、git checkout、git clean，也不清空目录。
11. 先检查现有 package.json、.gitignore、FrameSequence.vue、ImmersiveLandingView.vue 和帧资源，再做最小范围集成。
12. Blender 负责素材质感；浏览器性能必须依靠单帧绘制、ImageBitmap LRU 和有限并发解决。不能把“换成 Blender”当成性能优化本身。

三、建立目录

请创建并实现以下结构：

blender/
  README.md
  config/
    warehouse.json
  scripts/
    common.py
    materials.py
    geometry.py
    animation.py
    build_scene.py
    render_sequence.py
    validate_scene.py
  generated/
    .gitkeep
  renders/
    png/.gitkeep
    preview/.gitkeep
    qa/.gitkeep

frontend/scripts/
  convert-blender-frames.mjs
  validate-blender-frames.mjs

scripts/
  build-blender-scene.ps1
  render-blender-frames.ps1
  preview-blender-frames.ps1

frontend/public/frames/blender/
  manifest.json
  poster.webp
  0001.webp ... 0096.webp

将 *.blend、blender/renders/png、临时输出和未压缩 PNG 加入 .gitignore。保留目录占位文件。最终通过校验的 WebP、poster 和 manifest 可以提交 Git。

四、warehouse.json

建立结构清晰、带单位说明的配置，至少包含：

- seed: 20260715
- frameCount: 96
- fps: 24
- resolution: 1600×900
- renderEngine: BLENDER_EEVEE_NEXT
- warehouseSizeMeters: 38×25
- logicalGrid: 31×21
- rackCount: 24
- rackLayout: 6×4
- rackLevels: 4
- stationCount: 2
- agvCount: 5
- 货架、工作站、AGV 的尺寸
- 主通道和横向通道宽度
- 相机关键姿态
- 动画归一化时间点
- 灯光参数和调色板
- webpBudgetMiB: 12
- webpQuality: 74
- posterQuality: 82

所有动画时间通过 frame_at(progress) 将 0～1 映射为实际帧。不得在 animation.py 中把业务动作写死为仅适用于 96 帧的绝对帧号，确保 96 和 120 帧具有相同节奏。

五、程序化场景

场景全部由 bpy 生成，不使用任何外部模型和图片贴图：

1. 仓库
   - 尺寸 38×25 米，对应 31×21 逻辑网格。
   - 深蓝黑粗糙地面，带轻微反射。
   - 地面安全标线、网格、停靠区、通道方向箭头。
   - 墙体只保留轮廓和少量结构梁，避免遮挡主视角。
   - 顶部钢梁和半透明顶棚放入独立 ROOF 集合。

2. 货架
   - 24 组，6×4 排布，每组 4 层。
   - 构建一套 RACK_PROTOTYPE，包含立柱、横梁、层板和少量货箱。
   - 使用 Collection Instance 或共享 mesh data 复用，不能复制 24 份独立高面数几何。
   - 固定随机种子生成不同占用率和青/橙货箱分布。

3. AGV
   - 5 辆，命名 AGV_01～AGV_05。
   - 低多边形但精致：圆角底盘、4 个轮子、顶部传感器、状态灯、发光侧条。
   - 小段数 Bevel，不做高成本细分。
   - 正常状态青蓝，改派状态橙色，故障状态红色。

4. 工作站和路线
   - 2 个工作站，命名 STATION_01～STATION_02。
   - 包括输送台、状态灯、地面停靠标记。
   - ROUTE_PRIMARY 为贴地青色发光 Curve。
   - ROUTE_REROUTE 为贴地橙色发光 Curve。
   - 路径位置应符合通道，不得穿过货架。

5. 故障效果
   - 故障 AGV 状态灯转红并停止。
   - 2～3 个红色扩散圆环。
   - 改派路径和接管车辆随后亮起。
   - 可以使用扫描平面和沿 Curve 运动的光点。
   - 不使用 Motion Blur、重度 Bloom 或镜头光斑来掩盖运动。

集合名称固定为：
ENV、RACK_PROTOTYPE、RACKS、AGVS、STATIONS、ROOF、ROUTES、FX、LIGHTS、CAMERA。

主要对象名称固定为：
CAM_Main、TARGET_Main、AGV_01～05、RACK_01～24、STATION_01～02、ROUTE_PRIMARY、ROUTE_REROUTE。

六、视觉风格

方向是“深色电影感工业数字孪生”：

- 主背景：#02080D、#061820。
- 货架金属：深枪灰和蓝灰。
- 实时状态：高亮青色。
- 正常 AGV：青蓝色。
- 改派：橙色。
- 故障：红色。
- 环境低饱和，只让路线、状态灯和关键货箱发光。
- 地面有轻微粗糙反射，但不能像镜子。
- 使用冷色主 Area Light、暖色侧光和顶部柔光。
- 可用轻量 Compositor Fog Glow，但必须可以在配置中关闭。
- 色彩管理使用 AgX 和中高对比 Look，属性不存在时兼容回退。
- 禁止重度景深、重度 Bloom、镜头污渍、镜头光斑和 Motion Blur。
- 不把标题、数字、按钮或其他 UI 文本烘焙进 Blender 帧。

第一帧仓库主体偏右，左侧保留暗色负空间，供首页标题使用。中间帧突出通道、路径、AGV 故障和接管。最后一帧变成完整数字孪生俯视全景，构图应适合淡入实时驾驶舱。

七、镜头与故事节奏

相机与独立 TARGET_Main 同时关键帧动画，使用 Track To 或 Damped Track。相机与 Target 的位置 F-Curve 使用 BEZIER + AUTO_CLAMPED，避免越过关键点、抖动或穿模。焦距可在 30～55 mm 轻微变化。

归一化时间线：

- 0.00～0.18：高位广角建立仓库，主体偏右，左侧留白。
- 0.18～0.36：镜头向入口推进，青色主路径点亮。
- 0.36～0.54：低位进入主通道，跟随 AGV_02，掠过货架和工作站。
- 0.54～0.62：AGV_02 突然停止，状态灯转红，故障圆环扩散。
- 0.62～0.76：AGV_04 接管任务，橙色改派路径出现并开始移动。
- 0.68～0.88：镜头升高，屋顶向上拆解；货架奇偶行轻微向两侧展开。
- 0.88～1.00：回到稳定俯视全景，呈现完整路线、车辆和仓库拓扑。

第一帧和最后一帧必须都能长时间停留；动作不能刚好被裁断。货架展开幅度要克制，不破坏仓库结构。屋顶升起时可以轻微旋转，但不能遮挡镜头。

八、Python 文件职责

common.py：
- 只解析 Blender 命令行中 -- 后的自定义参数。
- 实现 reset_scene、ensure_collection、read_config、frame_at、set_fcurve_interpolation、ensure_directory。
- 固定 random 和任何可用随机源的种子。
- 检查 Blender 版本和 EEVEE Next 可用性。
- 安全设置 AgX；属性不存在时回退并提示。

materials.py：
- 使用节点式 Principled BSDF 创建材质。
- 创建 Floor、GridLine、RackMetal、ShelfDeck、CrateCyan、CrateAmber、AGVCyan、AGVOrange、FaultRed、GlassRoof、PathCyan、PathOrange、Station 等材质。
- 发光效果使用 Emission 节点和少量真实灯光。
- 材质函数应可复用，同名材质不得重复创建。
- 不加载任何外部图片。

geometry.py：
- 建立地面、标线、墙体轮廓、结构梁。
- 地面网格尽量合并为一个 mesh 或少量 Curve，不能创建数百个独立对象。
- 创建货架原型并实例化为 24 组。
- 创建 2 个工作站和 5 辆 AGV。
- 创建 ROOF、主路径、改派路径、故障环、扫描平面和路径光点。
- 每个构建函数返回创建对象，禁止依赖脆弱的“当前选中对象”状态。

animation.py：
- 创建 CAM_Main、TARGET_Main 和相机跟踪约束。
- 设置不少于 6 个相机/Target 关键姿态。
- AGV_02 在约 0.18～0.54 沿主路径运动，随后停止并故障。
- AGV_04 在约 0.62 开始沿改派路线运动。
- 动画状态灯、路径发光强度、扩散圆环、扫描平面、屋顶和货架展开。
- 全部关键帧基于 frame_at(progress)。
- 对位置曲线统一设置 AUTO_CLAMPED。

build_scene.py：
- 从空场景开始并调用各模块。
- 设置 frame_start、frame_end、24 fps、1600×900、100%。
- 使用 EEVEE Next，禁用 Motion Blur。
- 设置世界背景、灯光、合理阴影和采样。
- 设置活动相机为 CAM_Main。
- 保存到命令行指定的 .blend。
- 最终打印对象数、货架数、AGV 数、工作站数、帧范围和绝对保存路径。

render_sequence.py：
- 支持 --output、--start、--end、--resume、--resolution-scale。
- 在一次 Blender 进程中逐帧渲染 PNG，命名 frame_0001.png。
- --resume 时只跳过尺寸正确、非空且能被读取的已有帧。
- 每帧输出进度、单帧耗时和预计剩余时间。
- 失败返回非零退出码。
- 不得为每一帧重新启动一次 Blender。
- PNG 使用 RGB，不要求 Alpha。

validate_scene.py：
- 检查活动相机和 TARGET_Main。
- 检查恰好 24 个货架、5 辆 AGV、2 个工作站。
- 检查帧范围、fps、分辨率和 EEVEE Next。
- 检查 Motion Blur 关闭。
- 检查主要对象在合理边界内。
- 检查第一帧、中间帧、故障帧、最后一帧相机没有穿进模型。
- 检查不存在丢失的外部贴图、链接库或缓存。
- 验证失败返回非零退出码并列出所有问题。

九、PowerShell 自动化

build-blender-scene.ps1：
- 参数 FrameCount，ValidateSet 仅允许 96、120，默认 96。
- 参数 BlenderExe 可选。
- 按顺序查找 Blender：显式 -BlenderExe、BLENDER_EXE 环境变量、Get-Command blender、C:\Program Files\Blender Foundation 下常见版本。
- 找不到时输出安装提示和 BLENDER_EXE 设置示例，退出 1，不自动下载。
- 使用参数数组安全调用：
  blender --background --factory-startup --python blender/scripts/build_scene.py -- --config ... --output ... --frames 96
- 构建后再调用 validate_scene.py。
- 每一步检查 $LASTEXITCODE。

render-blender-frames.ps1：
- 支持 FrameCount、Resume、Preview、ResolutionScale、BlenderExe。
- Preview 仅渲染第 1、25%、50%、75%、最后一帧。
- 正式模式断点渲染完整序列，然后调用 Sharp 转换和帧校验。
- 任一步失败立即停止，不能保留“看起来成功”的半成品正式目录。
- 所有路径通过 Join-Path、Resolve-Path、-LiteralPath 或参数数组处理，不拼接危险命令字符串。

preview-blender-frames.ps1：
- 以 50% 分辨率生成五帧预览和 contact sheet。
- 输出到 blender/renders/preview，不覆盖正式帧。
- 完成后尝试打开 contact sheet；无法打开时仅打印绝对路径。

十、Sharp 转换与校验

convert-blender-frames.mjs：
- 使用项目现有 sharp 依赖。
- 严格读取 frame_0001.png 等连续 PNG，缺一帧即失败。
- 输出 frontend/public/frames/blender/0001.webp 等。
- resize 为 1600×900、fit cover。
- 初始 quality 74、effort 5 或 6、smartSubsample。
- 如果总大小超过 12 MiB，依次按 71、68、65 重新编码；仍超预算则失败。
- 第一帧额外生成质量 82 的 poster.webp。
- 生成 manifest.json，包含 frameCount、width、height、format、quality、totalBytes、averageBytes、generatedAt、source、cameraStages。
- 生成五帧 QA contact sheet 到 blender/renders/qa。
- 先写临时目录，全部转换和校验成功后再原子替换正式输出，避免失败破坏旧素材。

validate-blender-frames.mjs：
- 检查帧数量、连续编号、尺寸、格式和非零文件。
- 检查总大小不超过预算。
- 检查 poster、manifest 和真实文件一致。
- 输出平均单帧大小、总大小和理论 RGBA 解码内存。
- 明确提醒：96 张 1600×900 RGBA 全量解码约占 527 MiB，前端绝不能全量缓存。

十一、前端接入与性能

检查现有 FrameSequence.vue，只做必要集成：

- baseUrl 支持 /frames/blender/，frameCount 从 manifest 或环境变量获得。
- poster 首屏立即展示；第一张 ImageBitmap 可用后无闪烁接管。
- 使用 fetch → Blob → createImageBitmap。
- LRU 上限 14 张，可配置范围 12～18；淘汰时必须调用 ImageBitmap.close()。
- 当前方向前方预取 8 帧、后方预取 5 帧；反向滚动时交换方向。
- 同时下载最多 4 张。
- Canvas backing resolution 不高于 1600×900，devicePixelRatio 上限 1.15～1.25。
- 当前整数帧没变化时不重复 drawImage。
- 每次绘制只能调用一次 drawImage，只画 round(frameFloat) 对应的单帧。
- 删除相邻帧 alpha crossfade、动态模糊、CSS blur 和“插帧”逻辑。
- 页面隐藏时暂停 RAF 并清理惯性速度。
- prefers-reduced-motion 直接显示 poster 或立即定位目标帧，不滑行。
- 移动端默认只显示 poster；如果保留序列，另产出 960×540 低清版本。

不要在首页同时常驻多个 WebGL Canvas。首页由 Blender 帧序列负责电影感，实时 TresJS 只放在 /cockpit 驾驶舱；如果以后要做衔接，只在最后一个镜头延迟挂载实时 Canvas，并在完全淡入后释放帧缓存。

十二、真实滚轮惯性定义

用户说的惯性是：停止滚轮输入后，画面仍按最后滚动方向凭余速继续走 2～5 张真实离散帧，然后因摩擦自然停下。

它不是：
- 弹簧追赶 scroll target。
- 松手后回到 target。
- 两帧 alpha 混合。
- Motion Blur。
- CSS blur。
- AI 补帧。

实现状态至少包含：
- position：浮点帧位置。
- target：最新原始滚动位置，仅用于记录，不用弹簧吸附。
- velocity：帧/秒。
- lastInputTime。
- coastOrigin。
- coasting。

每次 ScrollTrigger 进度变化时：
1. 计算新的绝对帧 target 和 delta = target - previousTarget。
2. position 随输入 delta 前进，不要突然抹掉已经产生的小幅余速偏移。
3. 根据 delta / dt 估计 velocity，并限速。
4. 新输入反向时，立即抵消旧方向速度，再建立新方向速度。
5. 更新 lastInputTime，退出 coasting。

停止输入 55～70 ms 后进入滑行，每个 RAF：

position += velocity * dt
velocity *= exp(-friction * dt)

约束：
- coastOrigin 起最多多走 5 帧，最少应能看到 2 个离散帧变化。
- 速度低于阈值后归零，停在 round(position)。
- 滑行后不回弹到 target。
- 首尾边界立即归零。
- 反向输入立即改变趋势，不能先沿旧方向继续漂。
- reduced-motion 模式关闭滑行。

建议初始参数：releaseDelayMs 64、friction 9.5、maxVelocity 58 frames/s、stopVelocity 1.15 frames/s、maxCoastFrames 5。以浏览器实测为准微调，但不能改变 2～5 帧、不回弹、无混合的语义。

十三、测试

单元测试至少覆盖：
- 正向输入松手后继续前进并最终停止。
- 反向输入松手后继续后退。
- 额外路程不超过 5 帧。
- 首尾边界停止。
- 释放延迟期间不错误滑行。
- 最终帧不被弹回 target。
- reduced-motion 立即定位。

Playwright 惯性 QA 必须使用真实 page.mouse.wheel，不要只调用 window.scrollBy。测试过程：
1. 进入 #story 并等待首批位图。
2. 连续发送 2～4 次同方向 wheel，间隔 16～35 ms。
3. 停止输入，立即记录 releaseFrame 和 releaseTarget。
4. 每 30～40 ms 采样 data-frame、data-target-frame、data-gliding，共约 500 ms。
5. 断言目标相对初始值确实前进。
6. 断言松手后帧号仍至少发生 2 次同方向整数变化。
7. 断言总余滑不超过 5 帧。
8. 断言采样不回退，最终 gliding=false。
9. 断言最终帧不会被拉回 releaseTarget。
10. 断言 data-cache-size 不超过 LRU 上限。
11. 再做一次反向 wheel，验证旧速度立即被抵消并向反方向滑行。

视觉 QA 至少输出 1600×900 的首页、故事第 2 幕、故障第 4 幕和移动端截图，并检查浏览器 pageerror、console error、缺图和布局溢出。

十四、README

blender/README.md 必须说明：
- 推荐 Blender 版本。
- 如何设置 BLENDER_EXE。
- 如何生成 .blend。
- 如何渲染五帧预览。
- 如何断点续渲 96/120 帧。
- 如何转换、压缩、校验和切换前端 baseUrl。
- 输出目录和 Git 策略。
- 常见故障：找不到 Blender、EEVEE 引擎不可用、显卡/驱动问题、缺帧、总大小超 12 MiB。
- Blender 提升的是素材质量；单帧绘制和 LRU 才是浏览器流畅度的关键。

十五、最终验收

1. 从 factory scene 可一条命令生成 storagepulse.blend。
2. 场景中恰好有 24 组货架、5 辆 AGV 和 2 个工作站。
3. 96 与 120 帧均可构建，动画比例一致。
4. 第一、中间、故障、最后镜头构图完整，无明显穿模。
5. 默认 96 帧 WebP 为 1600×900，总大小不超过 12 MiB。
6. 正式帧从 0001 连续编号，无缺帧。
7. Blender Motion Blur 关闭，前端无双帧交叉混合。
8. 停止滚轮后同方向继续滑行 2～5 个离散帧，自然停止且不回弹。
9. 前端最多保留 14 张已解码 ImageBitmap；若配置调整也不得超过 18 张。
10. PowerShell 脚本在带空格的 Windows 路径下工作。
11. 首页不同时常驻多个 WebGL Canvas。
12. 不修改任何后端或基础设施文件。
13. 实际运行当前环境能运行的所有验证。
14. 如果 Blender 未安装，完成全部源码、脚本和静态检查后明确列出唯一阻塞，不得声称渲染成功。

完成后请报告：
- 新增与修改文件。
- Blender 检测路径和版本。
- 场景对象统计。
- 五帧预览与正式渲染状态。
- 帧数、分辨率、WebP 总大小和平均大小。
- 前端 LRU 上限与最大并发数。
- 惯性 QA 实测余滑帧数。
- 所有已运行测试和结果。
- 尚未验证的项目，不得省略。
```

## 预期命令形态

工程完成后，日常应该只需要以下命令：

```powershell
# 可选：如果 Blender 不在 PATH
$env:BLENDER_EXE = 'C:\Program Files\Blender Foundation\Blender 4.5\blender.exe'

# 从零构建并校验场景
.\scripts\build-blender-scene.ps1 -FrameCount 96

# 先看五帧低清预览
.\scripts\preview-blender-frames.ps1 -FrameCount 96

# 确认构图后，断点渲染完整序列并转换 WebP
.\scripts\render-blender-frames.ps1 -FrameCount 96 -Resume
```

不要在没有看过五帧 contact sheet 的情况下直接渲染完整序列。先确认首帧留白、通道跟拍、故障红灯、橙色改派和最终俯视五个关键构图，再投入完整渲染时间。
