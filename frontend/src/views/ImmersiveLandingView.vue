<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ArrowRight, Connection, DataAnalysis, Lightning, Monitor, VideoPlay } from '@element-plus/icons-vue'
import gsap from 'gsap'
import { ScrollTrigger } from 'gsap/ScrollTrigger'
import BrandMark from '@/components/common/BrandMark.vue'
import FrameSequence from '@/components/narrative/FrameSequence.vue'
import WarehouseScene from '@/components/warehouse/WarehouseScene.vue'

gsap.registerPlugin(ScrollTrigger)

const root = ref<HTMLElement>()
const frameSequence = ref<InstanceType<typeof FrameSequence>>()
const storyStage = ref(0)
const pointerX = ref(0)
const pointerY = ref(0)
const frameBaseUrl = import.meta.env.VITE_FRAME_BASE_URL ?? '/frames/'
let context: gsap.Context | undefined

const sceneTransform = computed(() => ({
  transform: `translate3d(${pointerX.value * -10}px, ${pointerY.value * -7}px, 0) scale(1.035)`,
}))

const storySteps = [
  {
    index: '01', code: 'SENSE / 感知', title: '每一辆车，\n都在实时发声。',
    copy: '5Hz 位置遥测持续抵达，目标坐标由服务端权威计算。页面只负责平滑插值，让真实状态变成可以直接感知的空间运动。',
    tags: ['WebSocket 增量同步', '旧序列自动丢弃', '双端延迟 < 1s'],
  },
  {
    index: '02', code: 'THINK / 决策', title: '事件开始流动，\n仓库开始思考。',
    copy: '任务写入 MySQL 与 Outbox，Kafka 驱动 A* 调度与 Redis 热状态投影。一次点击背后，是一条可观察的数据脉搏。',
    tags: ['A* 路径规划', 'Kafka 事件总线', 'Redis 实时投影'],
  },
  {
    index: '03', code: 'ACT / 行动', title: '故障不是终点，\n而是下一次调度。',
    copy: '车辆故障后任务自动回队，最近空闲 AGV 接管路线。告警、改派、完成与审计记录在同一秒内同步给所有屏幕。',
    tags: ['故障自动改派', '多端状态一致', '全链路可追溯'],
  },
]

function handlePointer(event: MouseEvent) {
  pointerX.value = event.clientX / window.innerWidth - .5
  pointerY.value = event.clientY / window.innerHeight - .5
}

onMounted(() => {
  context = gsap.context(() => {
    gsap.from('.hero-copy > *, .hero-hud, .hero-rail', {
      y: 34, duration: .9, stagger: .075, ease: 'power3.out',
    })
    gsap.from('.hero-scene', { scale: 1.12, duration: 1.7, ease: 'power3.out' })
    gsap.to('.hero-scene', {
      yPercent: 12, scale: 1.12, ease: 'none',
      scrollTrigger: { trigger: '.hero', start: 'top top', end: 'bottom top', scrub: .65 },
    })
    document.querySelectorAll<HTMLElement>('.story-step').forEach((step, index) => {
      ScrollTrigger.create({
        trigger: step, start: 'top 56%', end: 'bottom 44%',
        onEnter: () => (storyStage.value = index),
        onEnterBack: () => (storyStage.value = index),
      })
      gsap.from(step.querySelectorAll('.story-step__inner > *'), {
        y: 42, opacity: 0, stagger: .08, ease: 'power2.out',
        scrollTrigger: { trigger: step, start: 'top 78%', end: 'top 52%', scrub: .7 },
      })
    })
    ScrollTrigger.create({
      trigger: '.story',
      endTrigger: '.story-step:nth-child(2)',
      start: 'top top',
      end: 'top top',
      scrub: true,
      onUpdate: (self) => frameSequence.value?.setProgress(self.progress),
    })
  }, root.value)
})

onBeforeUnmount(() => context?.revert())
</script>

<template>
  <div ref="root" class="immersive" @mousemove="handlePointer">
    <div class="noise" />
    <header class="nav">
      <RouterLink class="brand" to="/" aria-label="StoragePulse 首页"><BrandMark inverted /></RouterLink>
      <nav><a href="#twin">数字孪生</a><a href="#story">调度闭环</a><a href="#stack">技术脉搏</a></nav>
      <div class="nav__actions"><RouterLink to="/login">登录</RouterLink><RouterLink class="nav__cta" to="/login">进入驾驶舱 <ArrowRight /></RouterLink></div>
    </header>

    <main>
      <section id="twin" class="hero">
        <div class="hero-scene" :style="sceneTransform">
          <WarehouseScene :interactive="true" transparent />
        </div>
        <div class="hero-grid" />
        <div class="hero-vignette" />

        <div class="hero-copy">
          <p class="eyebrow"><span class="live-dot" /> WAREHOUSE DIGITAL TWIN · LIVE</p>
          <h1>让仓库<br /><em>自己思考。</em></h1>
          <p class="hero-copy__lead">不需要真实航拍，也不依赖外部模型。24 组货架、5 辆 AGV 与每一条路线，都由数据和几何体实时生成。</p>
          <div class="hero-actions">
            <RouterLink class="button button--primary" to="/login">启动实时调度 <ArrowRight /></RouterLink>
            <a class="button button--glass" href="#story"><VideoPlay /> 沉浸浏览</a>
          </div>
        </div>

        <aside class="hero-hud">
          <div class="hud-title"><span>SYSTEM PULSE</span><i>LIVE</i></div>
          <div class="hud-wave"><i v-for="n in 28" :key="n" :style="{ height: `${9 + (n * 17) % 36}px`, animationDelay: `${n * -0.07}s` }" /></div>
          <dl><div><dt>消息速率</dt><dd>184 <small>evt/min</small></dd></div><div><dt>调度耗时</dt><dd>86 <small>ms</small></dd></div><div><dt>链路状态</dt><dd class="online">ONLINE</dd></div></dl>
        </aside>

        <div class="hero-rail">
          <div><span>ACTIVE AGV</span><strong>05</strong><small>/ 05</small></div>
          <div><span>LIVE TASKS</span><strong>12</strong><small>RUNNING</small></div>
          <div><span>STOCK ACCURACY</span><strong>99.92</strong><small>%</small></div>
          <div><span>EVENT LATENCY</span><strong>&lt; 120</strong><small>MS</small></div>
        </div>
        <a class="scroll-cue" href="#story"><span>SCROLL TO EXPLORE</span><i /></a>
      </section>

      <section class="manifesto">
        <p>THE WAREHOUSE IS SPEAKING</p>
        <h2>你看到的不只是一张大屏，<br />而是一个正在运行的系统。</h2>
        <div><span>空间</span><i />数据进入场景<span>事件</span><i />驱动实时决策<span>算法</span><i />改变物理运动</div>
      </section>

      <section id="story" class="story">
        <div class="story-visual">
          <div class="story-sequence" :class="{ 'story-sequence--visible': storyStage === 0 }">
            <FrameSequence ref="frameSequence" :base-url="frameBaseUrl" :frame-count="48" />
          </div>
          <div class="story-live" :class="{ 'story-live--visible': storyStage > 0 }">
            <WarehouseScene :stage="storyStage + 1" :interactive="false" />
          </div>
          <div class="story-shade" />
          <div class="story-corner story-corner--tl" /><div class="story-corner story-corner--br" />
          <div class="story-status"><span><i /> SIMULATION RUNNING</span><b>STAGE 0{{ storyStage + 1 }}</b></div>
          <div class="story-coordinate">31 × 21 GRID<br />24 RACKS / 05 AGV</div>
          <div class="story-scroll-hint" :class="{ hidden: storyStage > 0 }"><i><b /></i><span>滚轮控制镜头 · INERTIA ON</span></div>
        </div>
        <div class="story-copy">
          <article v-for="(step, index) in storySteps" :key="step.index" class="story-step" :class="{ active: storyStage === index }">
            <div class="story-step__inner">
              <div class="step-index">{{ step.index }} <span>/ 03</span></div>
              <p class="section-code">{{ step.code }}</p>
              <h3>{{ step.title }}</h3>
              <p class="step-copy">{{ step.copy }}</p>
              <ul><li v-for="tag in step.tags" :key="tag"><i />{{ tag }}</li></ul>
            </div>
          </article>
        </div>
      </section>

      <section id="stack" class="pulse-stack">
        <div class="pulse-stack__intro"><p class="section-code">ONE EVENT · FOUR LAYERS</p><h2>一次任务，穿过整条<br />技术链路。</h2><span>让中间件不再是 PPT 上的名词，而是答辩现场可以看见的因果关系。</span></div>
        <div class="pulse-flow">
          <article><span>01</span><Monitor /><small>COMMAND</small><strong>Vue / REST</strong><p>创建搬运任务</p></article>
          <i><b /></i>
          <article><span>02</span><Lightning /><small>EVENT</small><strong>Kafka / Outbox</strong><p>可靠发布与消费</p></article>
          <i><b /></i>
          <article><span>03</span><DataAnalysis /><small>STATE</small><strong>Redis / A*</strong><p>热状态与路径决策</p></article>
          <i><b /></i>
          <article><span>04</span><Connection /><small>REALTIME</small><strong>WebSocket / 3D</strong><p>多屏同步运动</p></article>
        </div>
      </section>

      <section class="final-cta">
        <div><p class="section-code">READY FOR DISPATCH</p><h2>下一秒，让它真正跑起来。</h2></div>
        <RouterLink class="button button--light" to="/login">进入 StoragePulse <ArrowRight /></RouterLink>
      </section>
    </main>
    <footer><BrandMark inverted /><span>3D SMART WAREHOUSE · COURSE DEMONSTRATION</span><b>© 2026 / STORAGEPULSE</b></footer>
  </div>
</template>

<style scoped>
.immersive { position: relative; overflow: clip; color: #dff8ff; background: #041016; }
.noise { position: fixed; z-index: 50; inset: 0; opacity: .035; pointer-events: none; background-image: url("data:image/svg+xml,%3Csvg viewBox='0 0 180 180' xmlns='http://www.w3.org/2000/svg'%3E%3Cfilter id='n'%3E%3CfeTurbulence type='fractalNoise' baseFrequency='.9' numOctaves='3' stitchTiles='stitch'/%3E%3C/filter%3E%3Crect width='100%25' height='100%25' filter='url(%23n)' opacity='.65'/%3E%3C/svg%3E"); mix-blend-mode: soft-light; }
.nav { position: absolute; z-index: 30; inset: 0 0 auto; display: flex; align-items: center; justify-content: space-between; width: min(1440px, 100%); height: 88px; margin: auto; padding: 0 4vw; border-bottom: 1px solid rgba(112, 225, 246, .12); }
.brand { text-decoration: none; }.nav nav { display: flex; gap: 34px; }.nav nav a, .nav__actions > a:first-child { color: #7898a3; font-size: 10px; letter-spacing: .04em; text-decoration: none; transition: color .2s; }.nav nav a:hover, .nav__actions > a:first-child:hover { color: #e4fbff; }.nav__actions { display: flex; align-items: center; gap: 23px; }.nav__cta { display: inline-flex; align-items: center; gap: 9px; min-height: 39px; padding: 0 14px; color: #06171d; border-radius: 5px; background: #7de9f7; font-size: 10px; font-weight: 700; text-decoration: none; box-shadow: 0 0 30px rgba(83, 222, 243, .2); }.nav__cta svg { width: 13px; }
.hero { position: relative; min-height: 900px; height: 100vh; overflow: hidden; background: radial-gradient(circle at 70% 48%, #10414d 0, #071d26 38%, #030d12 76%); }
.hero-scene { position: absolute; z-index: 1; inset: 0 -7vw 0 29vw; transition: transform .18s ease-out; }.hero-scene :deep(.warehouse-scene) { min-height: 100%; border-radius: 0; }.hero-scene :deep(.warehouse-scene__overlay) { display: none; }
.hero-grid { position: absolute; z-index: 2; inset: 0; opacity: .18; pointer-events: none; background-image: linear-gradient(rgba(79,210,233,.08) 1px, transparent 1px), linear-gradient(90deg, rgba(79,210,233,.08) 1px, transparent 1px); background-size: 88px 88px; mask-image: linear-gradient(90deg, #000, transparent 72%); }
.hero-vignette { position: absolute; z-index: 3; inset: 0; pointer-events: none; background: linear-gradient(90deg, rgba(3,12,17,.98) 0%, rgba(3,13,18,.8) 30%, rgba(3,13,18,.04) 64%, rgba(2,9,13,.2) 100%), linear-gradient(0deg, #030d12 0, transparent 20%, transparent 82%, rgba(3,13,18,.5) 100%); }
.hero-copy { position: relative; z-index: 5; display: flex; flex-direction: column; justify-content: center; width: min(600px, 46vw); height: 100%; margin-left: max(5vw, calc((100vw - 1440px) / 2 + 42px)); padding: 80px 0 130px; }
.eyebrow { display: flex; align-items: center; gap: 9px; margin: 0 0 28px; color: #62cbdc; font: 700 8px/1 var(--font-display); letter-spacing: .2em; }.live-dot { width: 7px; height: 7px; border: 1px solid #9effd6; border-radius: 50%; background: #48e7a7; box-shadow: 0 0 0 6px rgba(72,231,167,.08), 0 0 16px #48e7a7; animation: pulse 1.8s ease-in-out infinite; }
.hero h1 { margin: 0; color: #f1fcff; font: 720 clamp(68px, 7.2vw, 112px)/.88 var(--font-display); letter-spacing: -.075em; text-shadow: 0 13px 70px rgba(0,0,0,.52); }.hero h1 em { color: transparent; font-style: normal; background: linear-gradient(100deg, #5fe7fa 10%, #b6fbff 58%, #ffb16e); background-clip: text; -webkit-background-clip: text; }
.hero-copy__lead { max-width: 500px; margin: 31px 0 0; color: #829ea8; font-size: 14px; line-height: 1.9; }.hero-actions { display: flex; gap: 12px; margin-top: 34px; }
.button { display: inline-flex; align-items: center; justify-content: center; gap: 10px; min-height: 49px; padding: 0 20px; border-radius: 6px; font-size: 11px; font-weight: 700; text-decoration: none; transition: .25s ease; }.button svg { width: 14px; }.button:hover { transform: translateY(-2px); }.button--primary { color: #031318; background: #6fe6f5; box-shadow: 0 14px 40px rgba(55,205,230,.2), inset 0 0 0 1px rgba(255,255,255,.25); }.button--glass { color: #b4d1d9; border: 1px solid #244650; background: rgba(10,33,42,.56); backdrop-filter: blur(12px); }
.hero-hud { position: absolute; z-index: 6; top: 18%; right: max(3.6vw, calc((100vw - 1500px)/2)); width: 245px; padding: 16px; border: 1px solid rgba(99,218,239,.22); border-radius: 8px; background: linear-gradient(145deg, rgba(7,29,37,.78), rgba(4,16,22,.44)); box-shadow: 0 25px 80px rgba(0,0,0,.24), inset 0 0 35px rgba(67,213,235,.025); backdrop-filter: blur(16px); }.hero-hud::before, .hero-hud::after { content: ''; position: absolute; width: 12px; height: 12px; border-color: #68e0f0; }.hero-hud::before { top: -1px; left: -1px; border-top: 1px solid; border-left: 1px solid; }.hero-hud::after { right: -1px; bottom: -1px; border-right: 1px solid; border-bottom: 1px solid; }.hud-title { display: flex; justify-content: space-between; color: #7b9ca6; font: 700 7px/1 var(--font-display); letter-spacing: .16em; }.hud-title i { color: #5ee5b0; font-style: normal; }.hud-wave { display: flex; align-items: center; gap: 3px; height: 58px; margin: 13px 0 9px; border-block: 1px solid rgba(111,213,230,.09); }.hud-wave i { width: 4px; max-height: 41px; border-radius: 3px; background: linear-gradient(#7af0ff, #1f6c7b); animation: waveform 1.2s ease-in-out infinite alternate; }.hero-hud dl { display: grid; gap: 9px; margin: 0; }.hero-hud dl div { display: flex; justify-content: space-between; align-items: baseline; }.hero-hud dt { color: #64828c; font-size: 8px; }.hero-hud dd { margin: 0; color: #dffaff; font: 700 13px/1 var(--font-display); }.hero-hud small { color: #597680; font-size: 7px; }.hero-hud .online { color: #58e6ab; font-size: 8px; letter-spacing: .12em; }
.hero-rail { position: absolute; z-index: 6; right: 4vw; bottom: 32px; left: 4vw; display: grid; grid-template-columns: repeat(4, 1fr); border-block: 1px solid rgba(104,205,223,.16); background: rgba(3,15,20,.28); backdrop-filter: blur(8px); }.hero-rail > div { position: relative; display: flex; align-items: baseline; gap: 7px; min-height: 77px; padding: 21px 27px; border-right: 1px solid rgba(104,205,223,.13); }.hero-rail > div::before { content: ''; position: absolute; top: 0; left: 27px; width: 22px; height: 1px; background: #5ee5f5; box-shadow: 0 0 8px #5ee5f5; }.hero-rail span { position: absolute; top: 13px; color: #567681; font: 700 6px/1 var(--font-display); letter-spacing: .16em; }.hero-rail strong { margin-top: 10px; color: #e8faff; font: 650 24px/1 var(--font-display); }.hero-rail small { color: #55727c; font: 700 7px/1 var(--font-display); letter-spacing: .08em; }
.scroll-cue { position: absolute; z-index: 7; right: 3vw; bottom: 125px; display: flex; align-items: center; gap: 11px; color: #597984; font: 700 6px/1 var(--font-display); letter-spacing: .18em; text-decoration: none; transform: rotate(90deg); transform-origin: right bottom; }.scroll-cue i { display: block; width: 42px; height: 1px; overflow: hidden; background: #294650; }.scroll-cue i::after { content: ''; display: block; width: 45%; height: 100%; background: #6ce8f8; animation: scanline 1.8s ease-in-out infinite; }
.manifesto { padding: 165px max(6vw, calc((100vw - 1260px)/2)); text-align: center; background: radial-gradient(circle at 50% 45%, #0b2730, #041016 58%); }.manifesto > p, .section-code { margin: 0; color: #55d8ed; font: 700 8px/1 var(--font-display); letter-spacing: .2em; }.manifesto h2 { max-width: 940px; margin: 26px auto 42px; color: #eafaff; font: 650 clamp(42px,5vw,70px)/1.08 var(--font-display); letter-spacing: -.055em; }.manifesto > div { display: flex; align-items: center; justify-content: center; gap: 16px; color: #5f7c85; font-size: 10px; }.manifesto > div span { color: #c5e5eb; }.manifesto > div i { width: 34px; height: 1px; background: #24444e; }
.story { position: relative; display: grid; grid-template-columns: 58% 42%; min-height: 300vh; background: #030c11; }.story-visual { position: sticky; top: 0; z-index: 1; height: 100vh; overflow: hidden; border-right: 1px solid rgba(80,191,210,.14); background: #061820; }.story-sequence, .story-live { position: absolute; inset: 0; opacity: 0; transform: scale(1.035); transition: opacity .75s ease, transform 1.1s ease; }.story-sequence--visible, .story-live--visible { opacity: 1; transform: scale(1); }.story-live :deep(.warehouse-scene), .story-sequence :deep(.frame-sequence) { min-height: 100%; border-radius: 0; }.story-live :deep(.warehouse-scene__overlay) { top: 28px; left: 29px; right: 29px; }.story-shade { position: absolute; z-index: 2; inset: 0; pointer-events: none; background: linear-gradient(90deg, transparent 55%, rgba(2,9,13,.52)), linear-gradient(0deg, rgba(2,8,12,.5), transparent 28%, transparent 76%, rgba(2,9,13,.44)); }.story-corner { position: absolute; z-index: 4; width: 50px; height: 50px; border-color: rgba(103,223,241,.48); pointer-events: none; }.story-corner--tl { top: 24px; left: 24px; border-top: 1px solid; border-left: 1px solid; }.story-corner--br { right: 24px; bottom: 24px; border-right: 1px solid; border-bottom: 1px solid; }.story-status { position: absolute; z-index: 5; right: 35px; bottom: 34px; left: 35px; display: flex; justify-content: space-between; color: #65848e; font: 700 7px/1 var(--font-display); letter-spacing: .15em; }.story-status span { display: flex; align-items: center; gap: 8px; }.story-status i { width: 6px; height: 6px; border-radius: 50%; background: #4ce3a8; box-shadow: 0 0 9px #4ce3a8; }.story-status b { color: #a9d8df; }.story-coordinate { position: absolute; z-index: 5; top: 36px; right: 35px; color: #58747e; font: 600 7px/1.8 var(--font-display); letter-spacing: .12em; text-align: right; }
.story-scroll-hint { position: absolute; z-index: 6; bottom: 70px; left: 50%; display: flex; align-items: center; gap: 10px; color: #71949e; font: 700 7px/1 var(--font-display); letter-spacing: .12em; transform: translateX(-50%); transition: opacity .35s ease, transform .35s ease; pointer-events: none; }.story-scroll-hint.hidden { opacity: 0; transform: translate(-50%, 10px); }.story-scroll-hint > i { position: relative; display: block; width: 17px; height: 27px; border: 1px solid #477985; border-radius: 10px; }.story-scroll-hint b { position: absolute; top: 5px; left: 7px; width: 1px; height: 5px; border-radius: 2px; background: #76e8f6; animation: wheelHint 1.45s ease-in-out infinite; }
.story-copy { position: relative; z-index: 2; }.story-step { display: flex; align-items: center; min-height: 100vh; padding: clamp(54px, 6vw, 96px); opacity: .4; transition: opacity .35s ease; }.story-step.active { opacity: 1; }.story-step__inner { max-width: 500px; }.step-index { margin-bottom: 54px; color: #dff8fc; font: 650 27px/1 var(--font-display); }.step-index span { color: #3d5c65; font-size: 9px; }.story-step h3 { margin: 22px 0 27px; color: #eafaff; font: 650 clamp(39px,4.3vw,65px)/1.05 var(--font-display); letter-spacing: -.06em; white-space: pre-line; }.step-copy { color: #718e97; font-size: 13px; line-height: 1.92; }.story-step ul { display: grid; gap: 13px; margin: 30px 0 0; padding: 0; list-style: none; }.story-step li { display: flex; align-items: center; gap: 11px; color: #aac7ce; font-size: 10px; }.story-step li i { width: 19px; height: 1px; background: #48d4e8; box-shadow: 0 0 6px rgba(72,212,232,.5); }
.pulse-stack { padding: 150px max(5vw, calc((100vw - 1280px)/2)); background: linear-gradient(180deg, #061820, #07141a); }.pulse-stack__intro { display: grid; grid-template-columns: 1fr 1fr; align-items: end; }.pulse-stack__intro .section-code { grid-column: 1/-1; }.pulse-stack__intro h2 { margin: 22px 0 0; color: #e9faff; font: 650 clamp(42px,5vw,68px)/1.04 var(--font-display); letter-spacing: -.055em; }.pulse-stack__intro > span { max-width: 430px; justify-self: end; color: #708b94; font-size: 12px; line-height: 1.8; }.pulse-flow { display: grid; grid-template-columns: 1fr 48px 1fr 48px 1fr 48px 1fr; align-items: center; margin-top: 75px; }.pulse-flow article { position: relative; display: grid; min-height: 230px; padding: 27px; overflow: hidden; border: 1px solid #1c3c46; border-radius: 7px; background: linear-gradient(145deg, rgba(15,43,53,.9), rgba(7,23,30,.8)); }.pulse-flow article::after { content: ''; position: absolute; right: -30px; bottom: -45px; width: 120px; height: 120px; border-radius: 50%; background: rgba(59,204,228,.08); filter: blur(12px); }.pulse-flow article > span { position: absolute; top: 22px; right: 23px; color: #345761; font: 700 8px/1 var(--font-display); }.pulse-flow svg { width: 29px; color: #58ddef; }.pulse-flow small { align-self: end; margin-top: 50px; color: #47717c; font: 700 7px/1 var(--font-display); letter-spacing: .17em; }.pulse-flow strong { margin-top: 9px; color: #e1f7fc; font: 650 17px/1 var(--font-display); }.pulse-flow p { margin: 8px 0 0; color: #65838c; font-size: 9px; }.pulse-flow > i { position: relative; height: 1px; overflow: hidden; background: #21434d; }.pulse-flow > i b { position: absolute; width: 14px; height: 100%; background: #5ee8f7; box-shadow: 0 0 8px #5ee8f7; animation: flow 1.7s linear infinite; }
.final-cta { display: flex; align-items: center; justify-content: space-between; padding: 90px max(6vw, calc((100vw - 1280px)/2)); background: #64dff0; }.final-cta .section-code { color: #176270; }.final-cta h2 { margin: 14px 0 0; color: #06202a; font: 680 clamp(34px,4vw,55px)/1 var(--font-display); letter-spacing: -.055em; }.button--light { color: #dffaff; background: #061b22; box-shadow: 0 16px 40px rgba(2,24,31,.18); }
footer { display: flex; align-items: center; justify-content: space-between; padding: 34px max(5vw, calc((100vw - 1340px)/2)); color: #496973; background: #02090d; font: 600 7px/1 var(--font-display); letter-spacing: .13em; }footer b { font-weight: 600; }
@keyframes pulse { 50% { opacity: .55; box-shadow: 0 0 0 10px rgba(72,231,167,0), 0 0 18px #48e7a7; } }@keyframes waveform { to { transform: scaleY(.42); opacity: .46; } }@keyframes scanline { 0% { transform: translateX(-110%); } 100% { transform: translateX(250%); } }@keyframes flow { from { left: -15px; } to { left: 100%; } }@keyframes wheelHint { 0% { opacity: 0; transform: translateY(0); } 35% { opacity: 1; } 100% { opacity: 0; transform: translateY(9px); } }
@media (max-width: 1000px) { .nav nav { display: none; }.hero-scene { left: 12vw; opacity: .72; }.hero-copy { width: 70vw; }.hero-hud { display: none; }.story { grid-template-columns: 1fr; }.story-visual { z-index: 4; height: 52vh; min-height: 400px; border: 0; }.story-copy { margin-top: -1px; background: #030c11; }.story-step { min-height: 75vh; padding: 10vw; }.pulse-flow { grid-template-columns: 1fr 18px 1fr; gap: 12px; }.pulse-flow > i:nth-of-type(2) { display: none; }.pulse-flow article:nth-of-type(3) { grid-column: 1; }.pulse-flow article:nth-of-type(4) { grid-column: 3; }.pulse-stack__intro { grid-template-columns: 1fr; }.pulse-stack__intro > span { justify-self: start; margin-top: 25px; }.story-sequence--visible { opacity: 0; }.story-live { opacity: 1; } }
@media (max-width: 680px) { .nav { height: 72px; padding-inline: 5vw; }.nav__actions > a:first-child { display: none; }.hero { min-height: 790px; }.hero-scene { inset: 17% -70% 0 -20%; opacity: .58; }.hero-copy { justify-content: flex-start; width: auto; margin: 0; padding: 150px 6vw 160px; }.hero h1 { font-size: 64px; }.hero-copy__lead { max-width: 86%; }.hero-rail { right: 5vw; bottom: 25px; left: 5vw; grid-template-columns: 1fr 1fr; }.hero-rail > div { min-height: 62px; padding: 15px 18px; }.hero-rail strong { font-size: 18px; }.scroll-cue { display: none; }.manifesto { padding-block: 105px; }.manifesto > div { display: none; }.story-visual { height: 46vh; min-height: 340px; }.story-step { min-height: 70vh; }.pulse-flow { grid-template-columns: 1fr; }.pulse-flow > i { width: 1px; height: 20px; margin-left: 50%; }.pulse-flow article:nth-of-type(n) { grid-column: 1; }.pulse-flow > i:nth-of-type(2) { display: block; }.final-cta { align-items: flex-start; flex-direction: column; gap: 32px; }footer { align-items: flex-start; flex-direction: column; gap: 18px; } }
</style>
