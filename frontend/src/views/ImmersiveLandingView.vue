<script setup lang="ts">
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import { ArrowRight, VideoPlay } from '@element-plus/icons-vue'
import gsap from 'gsap'
import { ScrollTrigger } from 'gsap/ScrollTrigger'
import Lenis from 'lenis'
import 'lenis/dist/lenis.css'
import BrandMark from '@/components/common/BrandMark.vue'
import FrameSequence from '@/components/narrative/FrameSequence.vue'

gsap.registerPlugin(ScrollTrigger)

const root = ref<HTMLElement>()
const frameSequence = ref<InstanceType<typeof FrameSequence>>()
const storyStage = ref(0)
const storyProgress = ref(0)
const frameBaseUrl = import.meta.env.VITE_FRAME_BASE_URL ?? '/frames/'
const configuredFrameCount = Number(import.meta.env.VITE_FRAME_COUNT ?? 48)
const frameCount = Number.isFinite(configuredFrameCount) ? Math.max(24, Math.round(configuredFrameCount)) : 48
const heroPoster = `${frameBaseUrl}0001.webp`
const finalPoster = computed(() => `${frameBaseUrl}${String(frameCount).padStart(4, '0')}.webp`)
let context: gsap.Context | undefined
let lenis: Lenis | undefined
let lenisTicker: ((time: number) => void) | undefined
const updateScrollTrigger = () => ScrollTrigger.update()

function scrollToSection(selector: string) {
  const target = document.querySelector<HTMLElement>(selector)
  if (!target) return
  if (lenis) {
    lenis.scrollTo(target, { offset: -70, duration: 1.05 })
  } else {
    target.scrollIntoView({ behavior: window.matchMedia('(prefers-reduced-motion: reduce)').matches ? 'auto' : 'smooth' })
  }
}

const storySteps = [
  {
    index: '01', code: 'ORDER / 接入', title: '订单进入系统，\n目标货架被点亮。',
    copy: '任务与 Outbox 在同一个 MySQL 事务中落库。页面看到的不只是一次点击，而是一条可靠事件链真正开始运行。',
    tags: ['事务内写入任务与事件', '订单状态可以追溯', '失败后仍可补发'],
  },
  {
    index: '02', code: 'PLAN / 规划', title: '不是“最近”就够了，\n路径成本决定选择。',
    copy: '调度器把货架、单向通道和其他车辆视为约束，为每辆空闲 AGV 计算可行路径，再选择成本最低的一辆。',
    tags: ['A* 网格寻路', '通道方向约束', '空闲车辆成本比较'],
  },
  {
    index: '03', code: 'MOVE / 执行', title: '每一个坐标，\n都来自服务端。',
    copy: 'AGV 位置以 5Hz 发布到 Kafka，经 Redis 投影与 WebSocket 同步到所有屏幕。前端只负责平滑显示，不伪造任务完成。',
    tags: ['5Hz 权威遥测', '递增序列防止回跳', '双浏览器实时一致'],
  },
  {
    index: '04', code: 'RECOVER / 改派', title: '故障发生之后，\n任务继续向前。',
    copy: '故障车辆立刻停止，任务回到队列，另一辆 AGV 接管剩余路线。告警、改派与审计记录在同一条时间线上发生。',
    tags: ['故障自动回队', '空闲车辆重新选择', '告警与审计留痕'],
  },
]

const eventNodes = [
  { name: 'REST', detail: '创建任务' },
  { name: 'MYSQL', detail: '事务落库' },
  { name: 'OUTBOX', detail: '可靠发布' },
  { name: 'KAFKA', detail: '事件分发' },
  { name: 'A*', detail: '路径决策' },
  { name: 'REDIS', detail: '状态投影' },
  { name: 'WEBSOCKET', detail: '多端同步' },
]

onMounted(() => {
  if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) {
    lenis = new Lenis({
      // Keep the wheel responsive while retaining a clearly visible release
      // glide. Lower values felt like input lag on Windows precision wheels.
      lerp: 0.1,
      smoothWheel: true,
      syncTouch: false,
      wheelMultiplier: 0.88,
      touchMultiplier: 1,
      overscroll: true,
    })
    lenis.on('scroll', updateScrollTrigger)
    lenisTicker = (time) => lenis?.raf(time * 1_000)
    gsap.ticker.add(lenisTicker)
    gsap.ticker.lagSmoothing(0)
  }

  context = gsap.context(() => {
    gsap.from('.hero-kicker, .hero-title span, .hero-lead, .hero-actions, .hero-metrics', {
      y: 34, opacity: 0, duration: .9, stagger: .07, ease: 'power3.out',
    })
    gsap.to('.hero-poster__image', {
      scale: 1.08, yPercent: 3, ease: 'none',
      scrollTrigger: { trigger: '.hero', start: 'top top', end: 'bottom top', scrub: true },
    })
    gsap.to('.hero-content', {
      yPercent: -9,
      opacity: .18,
      ease: 'none',
      scrollTrigger: { trigger: '.hero', start: '52% top', end: 'bottom top', scrub: .45 },
    })
    gsap.fromTo('.chapter-strip__line', { scaleX: 0 }, {
      scaleX: 1,
      ease: 'none',
      scrollTrigger: { trigger: '.chapter-strip', start: 'top 92%', end: 'bottom 70%', scrub: .4 },
    })
    gsap.from('.story-intro [data-reveal]', {
      y: 48,
      opacity: 0,
      stagger: .08,
      ease: 'power3.out',
      scrollTrigger: { trigger: '.story-intro', start: 'top 72%', end: 'top 36%', scrub: .55 },
    })

    document.querySelectorAll<HTMLElement>('.story-step').forEach((step, index) => {
      ScrollTrigger.create({
        trigger: step, start: 'top 58%', end: 'bottom 42%',
        onEnter: () => (storyStage.value = index),
        onEnterBack: () => (storyStage.value = index),
      })
      gsap.fromTo(step.querySelector('.story-card'), {
        x: index % 2 === 0 ? -42 : 42,
        y: 78,
        opacity: 0,
      }, {
        keyframes: [
          { x: 0, y: 0, opacity: 1, duration: .34 },
          { x: 0, y: 0, opacity: 1, duration: .34 },
          { x: index % 2 === 0 ? 24 : -24, y: -70, opacity: 0, duration: .32 },
        ],
        ease: 'none',
        scrollTrigger: { trigger: step, start: 'top 91%', end: 'bottom 9%', scrub: .45 },
      })
      gsap.fromTo(step.querySelector('.story-step__boundary i'), { scaleX: 0 }, {
        scaleX: 1,
        ease: 'none',
        scrollTrigger: { trigger: step, start: 'top 82%', end: 'bottom 28%', scrub: .4 },
      })
    })

    ScrollTrigger.create({
      trigger: '.story',
      start: 'top top',
      end: 'bottom bottom',
      onUpdate: (self) => {
        storyProgress.value = self.progress
        frameSequence.value?.setProgress(self.progress)
      },
    })

    gsap.from('.event-node', {
      y: 24, opacity: 0, stagger: .08, ease: 'power2.out',
      scrollTrigger: { trigger: '.event-chain', start: 'top 72%', end: 'top 42%', scrub: .55 },
    })
    gsap.from('.chapter-divider__inner > *', {
      y: 42, opacity: 0, stagger: .08, ease: 'power3.out',
      scrollTrigger: { trigger: '.chapter-divider', start: 'top 72%', end: 'bottom 48%', scrub: .5 },
    })
    gsap.from('.event-chain__heading > *, .event-payload', {
      y: 44, opacity: 0, stagger: .1, ease: 'power3.out',
      scrollTrigger: { trigger: '.event-chain', start: 'top 78%', end: 'top 46%', scrub: .5 },
    })
    gsap.fromTo('.handoff > img', { scale: 1.1 }, {
      scale: 1,
      ease: 'none',
      scrollTrigger: { trigger: '.handoff', start: 'top bottom', end: 'bottom top', scrub: .5 },
    })
    gsap.from('.handoff__content > *', {
      y: 48, opacity: 0, stagger: .08, ease: 'power3.out',
      scrollTrigger: { trigger: '.handoff', start: 'top 72%', end: 'top 38%', scrub: .5 },
    })
  }, root.value)
  requestAnimationFrame(() => ScrollTrigger.refresh())
})

onBeforeUnmount(() => {
  context?.revert()
  if (lenisTicker) gsap.ticker.remove(lenisTicker)
  lenis?.off('scroll', updateScrollTrigger)
  lenis?.destroy()
  lenis = undefined
  lenisTicker = undefined
  gsap.ticker.lagSmoothing(500, 33)
})
</script>

<template>
  <div ref="root" class="immersive">
    <header class="nav">
      <div class="nav__inner">
        <RouterLink class="brand" to="/" aria-label="StoragePulse 首页"><BrandMark inverted /></RouterLink>
        <nav aria-label="首页章节">
          <a href="#story" @click.prevent="scrollToSection('#story')">调度故事</a>
          <a href="#event-chain" @click.prevent="scrollToSection('#event-chain')">事件链路</a>
          <a href="#handoff" @click.prevent="scrollToSection('#handoff')">实时驾驶舱</a>
        </nav>
        <div class="nav__actions">
          <RouterLink class="nav__login" to="/login">登录</RouterLink>
          <RouterLink class="nav__cta" to="/login">进入驾驶舱 <ArrowRight /></RouterLink>
        </div>
      </div>
    </header>

    <main>
      <section class="hero">
        <div class="hero-poster" aria-hidden="true">
          <img class="hero-poster__image" :src="heroPoster" alt="" fetchpriority="high" />
        </div>
        <div class="hero-wash" />
        <div class="hero-grid" />

        <div class="hero-content shell">
          <p class="hero-kicker"><i /> DIGITAL TWIN ONLINE <span>·</span> 5Hz TELEMETRY</p>
          <h1 class="hero-title"><span>仓库在流动。</span><span><em>系统在决策。</em></span></h1>
          <p class="hero-lead">一座完全由数据和几何体生成的智慧仓库。订单、路径、车辆与故障改派，都在同一个实时闭环里发生。</p>
          <div class="hero-actions">
            <RouterLink class="button button--primary" to="/login">启动实时调度 <ArrowRight /></RouterLink>
            <a class="button button--ghost" href="#story" @click.prevent="scrollToSection('#story')"><VideoPlay />观看一次任务</a>
          </div>
          <dl class="hero-metrics">
            <div><dt>AGV FLEET</dt><dd>05 <small>ONLINE</small></dd></div>
            <div><dt>WAREHOUSE</dt><dd>24 <small>RACKS</small></dd></div>
            <div><dt>EVENT LATENCY</dt><dd>&lt; 120 <small>MS</small></dd></div>
          </dl>
        </div>

        <a class="scroll-cue" href="#story" @click.prevent="scrollToSection('#story')"><span>SCROLL</span><i><b /></i></a>
        <div class="hero-coordinate" aria-hidden="true"><span>31°14′N</span><i /><span>121°29′E</span></div>
      </section>

      <div class="chapter-strip" aria-hidden="true">
        <div class="chapter-strip__line" />
        <div class="shell">
          <span>00</span>
          <strong>OPENING / SYSTEM OVERVIEW</strong>
          <small>SCROLL TO ENTER THE DISPATCH LOOP</small>
        </div>
      </div>

      <section class="story-intro shell">
        <div class="story-intro__index" data-reveal><span>01</span><i />04</div>
        <div data-reveal>
          <p class="section-label">ONE ORDER · FOUR ACTS</p>
          <h2>不要看一堆技术名词。<br />看一条任务如何穿过整个系统。</h2>
        </div>
        <p class="story-intro__copy" data-reveal>首页使用预渲染离散帧讲故事，实时 WebGL 只留给驾驶舱。这样镜头质感稳定，业务数据仍然是真实的。</p>
        <div class="story-intro__rule" data-reveal><span>CHAPTER 01</span><i /><b>DISPATCH NARRATIVE</b></div>
      </section>

      <section id="story" class="story" :class="`story--stage-${storyStage}`">
        <div class="story-stage">
          <FrameSequence ref="frameSequence" :base-url="frameBaseUrl" :frame-count="frameCount" external-momentum />
          <div class="story-stage__shade" />
          <div class="story-stage__tone" />
          <div :key="storyStage" class="story-stage__wipe" />
          <div class="story-stage__topline">
            <span><i /> ACT {{ storySteps[storyStage]?.index }} · {{ storySteps[storyStage]?.code }}</span>
            <b>{{ String(Math.round(storyProgress * 100)).padStart(2, '0') }}% / 100</b>
          </div>
          <ol class="story-rail" aria-label="故事进度">
            <li v-for="(step, index) in storySteps" :key="step.index" :class="{ active: storyStage === index }">
              <i /><span>{{ step.index }}</span>
            </li>
          </ol>
        </div>

        <div class="story-content">
          <article v-for="(step, index) in storySteps" :key="step.index" class="story-step" :class="{ 'story-step--right': index % 2 === 1 }">
            <div class="story-card">
              <header class="story-card__header">
                <div class="story-card__number">{{ step.index }} <span>/ 04</span></div>
                <p class="section-label">{{ step.code }}</p>
              </header>
              <div class="story-card__body">
                <h3>{{ step.title }}</h3>
                <p class="story-card__copy">{{ step.copy }}</p>
                <ul><li v-for="tag in step.tags" :key="tag"><i />{{ tag }}</li></ul>
              </div>
            </div>
            <div class="story-step__boundary" aria-hidden="true"><span>ACT {{ step.index }}</span><i /><b>{{ String(index + 1).padStart(2, '0') }} / 04</b></div>
          </article>
        </div>
      </section>

      <section class="chapter-divider">
        <div class="chapter-divider__inner shell">
          <span class="chapter-divider__index">02</span>
          <p class="section-label">UNDER THE SURFACE</p>
          <h2>镜头之外，<br /><em>每一次变化都有去向。</em></h2>
          <div class="chapter-divider__foot"><span>EVENTS</span><i /><span>STATE</span><i /><span>REALTIME</span></div>
        </div>
      </section>

      <section id="event-chain" class="event-chain">
        <div class="shell">
          <div class="event-chain__heading">
            <div><p class="section-label">VISIBLE INFRASTRUCTURE · CHAPTER 02</p><h2>一次点击，<br />七个节点。</h2></div>
            <p><strong>事件不是装饰。</strong>它让一次任务的可靠性、实时性与可观测性，都能在答辩现场被看见。</p>
          </div>
          <div class="event-flow">
            <article v-for="(node, index) in eventNodes" :key="node.name" class="event-node">
              <span>{{ String(index + 1).padStart(2, '0') }}</span>
              <strong>{{ node.name }}</strong>
              <small>{{ node.detail }}</small>
              <i v-if="index < eventNodes.length - 1"><b /></i>
            </article>
          </div>
          <div class="event-payload">
            <div><span>LIVE EVENT</span><i />storage.task-events.v1</div>
            <code>{ "eventType": "TASK_ASSIGNED", "aggregateId": "T-2026-0715", "agv": "AGV-04", "dispatchMs": 86 }</code>
          </div>
        </div>
      </section>

      <section id="handoff" class="handoff">
        <img :src="finalPoster" alt="智慧仓储数字孪生最终全景" loading="lazy" />
        <div class="handoff__shade" />
        <div class="handoff__chapter" aria-hidden="true"><span>03</span><i />REALTIME CONTROL</div>
        <div class="handoff__content shell">
          <p class="section-label">CHAPTER 03 · FROM FILM TO REALTIME</p>
          <h2>电影到这里结束。<br /><em>控制权交给你。</em></h2>
          <p>进入驾驶舱，创建一条真实任务，观察 A* 路径、AGV 移动、Kafka 消息与故障改派同步发生。</p>
          <RouterLink class="button button--primary" to="/login">进入实时驾驶舱 <ArrowRight /></RouterLink>
        </div>
      </section>
    </main>

    <footer>
      <div class="shell"><BrandMark inverted /><span>3D SMART WAREHOUSE · COURSE DEMONSTRATION</span><b>© 2026 STORAGEPULSE</b></div>
    </footer>
  </div>
</template>

<style scoped>
.immersive { --shell: min(1360px, calc(100vw - 96px)); position: relative; overflow: clip; color: #e8f9fc; background: #02090d; }
.shell { width: var(--shell); margin-inline: auto; }
.noise { position: fixed; z-index: 60; inset: 0; opacity: .025; pointer-events: none; background-image: url("data:image/svg+xml,%3Csvg viewBox='0 0 180 180' xmlns='http://www.w3.org/2000/svg'%3E%3Cfilter id='n'%3E%3CfeTurbulence type='fractalNoise' baseFrequency='.85' numOctaves='3' stitchTiles='stitch'/%3E%3C/filter%3E%3Crect width='100%25' height='100%25' filter='url(%23n)' opacity='.6'/%3E%3C/svg%3E"); mix-blend-mode: soft-light; }
.nav { position: fixed; z-index: 40; inset: 0 0 auto; height: 72px; border-bottom: 1px solid rgba(130,220,235,.1); background: linear-gradient(180deg, rgba(2,9,13,.82), rgba(2,9,13,.42)); backdrop-filter: blur(18px); }
.nav__inner { display: flex; align-items: center; justify-content: space-between; width: var(--shell); height: 100%; margin: auto; }.brand { text-decoration: none; }.nav nav { display: flex; gap: 36px; }.nav nav a, .nav__login { color: #77939a; font-size: 12px; text-decoration: none; transition: color .2s ease; }.nav nav a:hover, .nav__login:hover { color: #e6fbff; }.nav__actions { display: flex; align-items: center; gap: 22px; }.nav__cta { display: inline-flex; align-items: center; gap: 8px; min-height: 38px; padding: 0 15px; color: #031318; border-radius: 4px; background: #76e3f2; font-size: 11px; font-weight: 750; text-decoration: none; }.nav__cta svg { width: 13px; }
.hero { position: relative; min-height: 820px; height: 100svh; overflow: hidden; background: #02090d; }.hero-poster, .hero-wash, .hero-grid { position: absolute; inset: 0; }.hero-poster__image { width: 100%; height: 100%; object-fit: cover; object-position: center; transform: scale(1.015); }.hero-wash { z-index: 2; background: linear-gradient(90deg, rgba(2,9,13,.98) 0%, rgba(2,9,13,.88) 31%, rgba(2,9,13,.22) 61%, rgba(2,9,13,.18) 100%), linear-gradient(0deg, rgba(2,9,13,.96), transparent 30%, transparent 70%, rgba(2,9,13,.55)); }.hero-grid { z-index: 3; opacity: .18; background-image: linear-gradient(rgba(89,214,233,.08) 1px, transparent 1px), linear-gradient(90deg, rgba(89,214,233,.08) 1px, transparent 1px); background-size: 96px 96px; mask-image: linear-gradient(90deg, #000 0, rgba(0,0,0,.5) 40%, transparent 74%); }
.hero-content { position: relative; z-index: 5; display: flex; flex-direction: column; justify-content: center; height: 100%; padding-top: 60px; }.hero-kicker { display: flex; align-items: center; gap: 9px; margin: 0 0 24px; color: #75dceb; font: 750 11px/1 var(--font-display); letter-spacing: .16em; }.hero-kicker i { width: 7px; height: 7px; border-radius: 50%; background: #59e3ad; box-shadow: 0 0 0 7px rgba(89,227,173,.08), 0 0 16px #59e3ad; }.hero-kicker span { color: #46646d; }.hero-title { max-width: 780px; margin: 0; color: #eefcff; font: 720 clamp(64px, 6vw, 94px)/.97 var(--font-display); letter-spacing: -.038em; }.hero-title span { display: block; }.hero-title em { color: transparent; font-style: normal; background: linear-gradient(96deg, #6ee6f5, #baf8ff 58%, #ffad72); background-clip: text; -webkit-background-clip: text; }.hero-lead { max-width: 560px; margin: 28px 0 0; color: #8aa4ab; font-size: 16px; line-height: 1.85; }.hero-actions { display: flex; gap: 12px; margin-top: 34px; }.button { display: inline-flex; align-items: center; justify-content: center; gap: 10px; min-height: 50px; padding: 0 21px; border-radius: 5px; font-size: 12px; font-weight: 750; text-decoration: none; transition: transform .2s ease, border-color .2s ease; }.button svg { width: 15px; }.button:hover { transform: translateY(-2px); }.button--primary { color: #031419; background: #71e3f2; box-shadow: 0 16px 44px rgba(54,205,229,.19); }.button--ghost { color: #b6d1d7; border: 1px solid #2a4c55; background: rgba(5,20,27,.42); backdrop-filter: blur(10px); }
.hero-metrics { display: flex; gap: 0; margin: 56px 0 0; }.hero-metrics > div { min-width: 170px; padding-right: 34px; border-right: 1px solid rgba(106,200,217,.16); }.hero-metrics > div + div { padding-left: 34px; }.hero-metrics dt { margin-bottom: 10px; color: #52717a; font: 750 10px/1 var(--font-display); letter-spacing: .14em; }.hero-metrics dd { margin: 0; color: #e5faff; font: 700 25px/1 var(--font-display); }.hero-metrics small { margin-left: 5px; color: #64838b; font-size: 8px; letter-spacing: .09em; }.scroll-cue { position: absolute; z-index: 6; right: 40px; bottom: 42px; display: flex; align-items: center; gap: 12px; color: #66828a; font: 700 9px/1 var(--font-display); letter-spacing: .17em; text-decoration: none; }.scroll-cue > i { display: block; width: 54px; height: 1px; overflow: hidden; background: #294851; }.scroll-cue b { display: block; width: 22px; height: 100%; background: #71e5f4; animation: scan 1.7s ease-in-out infinite; }
.section-label { margin: 0; color: #65dced; font: 750 11px/1 var(--font-display); letter-spacing: .16em; }.story-intro { display: grid; grid-template-columns: 100px minmax(0, 1fr) 340px; gap: 44px; align-items: end; min-height: 72svh; padding-block: 130px; }.story-intro__index { align-self: start; color: #385861; font: 700 12px/1 var(--font-display); letter-spacing: .14em; }.story-intro h2 { max-width: 790px; margin: 22px 0 0; color: #ebfbfe; font: 680 clamp(43px, 4.7vw, 68px)/1.09 var(--font-display); letter-spacing: -.035em; }.story-intro__copy { margin: 0 0 8px; color: #78939a; font-size: 15px; line-height: 1.85; }
.story { position: relative; background: #02090d; }.story-stage { position: sticky; top: 0; z-index: 1; height: 100svh; min-height: 720px; overflow: hidden; }.story-stage :deep(.frame-sequence) { min-height: 100%; }.story-stage__shade { position: absolute; z-index: 2; inset: 0; pointer-events: none; background: linear-gradient(90deg, rgba(2,9,13,.82), rgba(2,9,13,.05) 53%, rgba(2,9,13,.2)), linear-gradient(0deg, rgba(2,9,13,.7), transparent 24%, transparent 77%, rgba(2,9,13,.45)); transition: background .45s ease; }.story--stage-1 .story-stage__shade, .story--stage-3 .story-stage__shade { background: linear-gradient(270deg, rgba(2,9,13,.84), rgba(2,9,13,.04) 54%, rgba(2,9,13,.18)), linear-gradient(0deg, rgba(2,9,13,.7), transparent 24%, transparent 77%, rgba(2,9,13,.45)); }.story-stage__topline { position: absolute; z-index: 4; top: 96px; right: 48px; left: 48px; display: flex; justify-content: space-between; color: #69858d; font: 750 9px/1 var(--font-display); letter-spacing: .16em; }.story-stage__topline span { display: flex; align-items: center; gap: 9px; }.story-stage__topline i { width: 6px; height: 6px; border-radius: 50%; background: #5ae4ad; box-shadow: 0 0 9px #5ae4ad; }.story-stage__topline b { color: #c5e9ee; }.story-rail { position: absolute; z-index: 5; top: 50%; right: 38px; display: grid; gap: 17px; margin: 0; padding: 0; list-style: none; transform: translateY(-50%); }.story-rail li { display: flex; align-items: center; justify-content: flex-end; gap: 9px; color: #45646c; font: 700 9px/1 var(--font-display); transition: color .25s ease; }.story-rail li i { width: 16px; height: 1px; background: #31515a; transition: width .25s ease, background .25s ease; }.story-rail li.active { color: #d6f7fb; }.story-rail li.active i { width: 34px; background: #6ee5f4; box-shadow: 0 0 8px rgba(110,229,244,.5); }
.story-content { position: relative; z-index: 3; margin-top: -100svh; pointer-events: none; }.story-step { display: flex; align-items: center; min-height: 100svh; padding: 110px max(6vw, calc((100vw - 1360px)/2)); }.story-step--right { justify-content: flex-end; }.story-card { position: relative; width: min(540px, 44vw); padding: 36px 40px 40px; border: 1px solid rgba(113,214,230,.16); background: linear-gradient(145deg, rgba(3,15,21,.88), rgba(3,14,20,.68)); box-shadow: 0 34px 90px rgba(0,0,0,.28); backdrop-filter: blur(18px); pointer-events: auto; }.story-card::before { content: ''; position: absolute; top: -1px; left: 40px; width: 42px; height: 1px; background: #6be4f4; box-shadow: 0 0 9px #6be4f4; }.story-card__number { margin-bottom: 36px; color: #e5f9fc; font: 700 25px/1 var(--font-display); }.story-card__number span { color: #49666e; font-size: 10px; }.story-card h3 { margin: 20px 0 24px; color: #edfcff; font: 680 clamp(35px, 2.7vw, 44px)/1.1 var(--font-display); letter-spacing: -.035em; white-space: pre-line; }.story-card__copy { margin: 0; color: #819ba2; font-size: 15px; line-height: 1.85; }.story-card ul { display: grid; gap: 12px; margin: 26px 0 0; padding: 0; list-style: none; }.story-card li { display: flex; align-items: center; gap: 10px; color: #b6d0d6; font-size: 13px; }.story-card li i { width: 17px; height: 1px; background: #5fdae9; }
.event-chain { padding: 150px 0 165px; background: radial-gradient(circle at 50% 18%, #0b2932, #041117 58%); }.event-chain__heading { display: grid; grid-template-columns: 1fr 440px; gap: 60px; align-items: end; }.event-chain h2 { margin: 20px 0 0; color: #ebfbfe; font: 680 clamp(45px, 5vw, 70px)/1 var(--font-display); letter-spacing: -.04em; }.event-chain__heading > p { margin: 0 0 3px; color: #7a959c; font-size: 15px; line-height: 1.8; }.event-flow { position: relative; display: grid; grid-template-columns: repeat(7, 1fr); margin-top: 78px; }.event-flow::before { content: ''; position: absolute; top: 57px; right: 7%; left: 7%; height: 1px; background: #21434c; }.event-node { position: relative; z-index: 1; display: flex; align-items: center; flex-direction: column; min-width: 0; text-align: center; }.event-node > span { color: #486a73; font: 700 9px/1 var(--font-display); }.event-node strong { display: grid; place-items: center; width: 86px; height: 86px; margin-top: 18px; border: 1px solid #28515b; border-radius: 50%; color: #def8fc; background: #071a21; box-shadow: 0 0 0 8px rgba(8,31,39,.8); font: 700 12px/1 var(--font-display); }.event-node small { margin-top: 17px; color: #728f96; font-size: 11px; }.event-node > i { position: absolute; top: 57px; left: calc(50% + 50px); width: calc(100% - 100px); height: 1px; overflow: hidden; }.event-node > i b { display: block; width: 20px; height: 100%; background: #68e3f2; box-shadow: 0 0 8px #68e3f2; animation: flow 1.8s linear infinite; }.event-payload { display: grid; grid-template-columns: 260px 1fr; align-items: center; margin-top: 70px; padding: 20px 24px; border: 1px solid rgba(102,208,224,.14); background: rgba(4,20,27,.62); }.event-payload > div { display: flex; align-items: center; gap: 8px; color: #65838b; font: 700 9px/1 var(--font-display); letter-spacing: .12em; }.event-payload > div i { width: 6px; height: 6px; border-radius: 50%; background: #5ae4ad; }.event-payload code { overflow: hidden; color: #a8cbd2; font: 500 12px/1.5 "SFMono-Regular", Consolas, monospace; white-space: nowrap; text-overflow: ellipsis; }
.handoff { position: relative; min-height: 820px; height: 92svh; overflow: hidden; }.handoff > img { width: 100%; height: 100%; object-fit: cover; }.handoff__shade { position: absolute; inset: 0; background: linear-gradient(90deg, rgba(2,9,13,.98), rgba(2,9,13,.78) 42%, rgba(2,9,13,.18) 72%), linear-gradient(0deg, rgba(2,9,13,.75), transparent 45%); }.handoff__content { position: absolute; inset: 0; display: flex; align-items: flex-start; justify-content: center; flex-direction: column; }.handoff h2 { max-width: 760px; margin: 23px 0 0; color: #ecfcff; font: 700 clamp(54px, 6vw, 88px)/.98 var(--font-display); letter-spacing: -.04em; }.handoff h2 em { color: #72e4f3; font-style: normal; }.handoff__content > p:not(.section-label) { max-width: 550px; margin: 28px 0 33px; color: #89a2a9; font-size: 15px; line-height: 1.85; }
footer { padding: 30px 0; color: #506f77; background: #01070a; font: 650 9px/1 var(--font-display); letter-spacing: .12em; }footer .shell { display: flex; align-items: center; justify-content: space-between; }footer b { font-weight: 650; }
@keyframes scan { from { transform: translateX(-110%); } to { transform: translateX(260%); } }@keyframes flow { from { transform: translateX(-30px); } to { transform: translateX(190px); } }
@media (max-width: 1050px) { .immersive { --shell: calc(100vw - 52px); }.nav nav { display: none; }.hero-wash { background: linear-gradient(90deg, rgba(2,9,13,.96), rgba(2,9,13,.65) 55%, rgba(2,9,13,.25)), linear-gradient(0deg, rgba(2,9,13,.94), transparent 40%); }.story-intro { grid-template-columns: 60px 1fr; }.story-intro__copy { grid-column: 2; max-width: 580px; margin-top: 10px; }.story-card { width: min(430px, 50vw); }.event-flow { grid-template-columns: repeat(4, 1fr); gap: 42px 0; }.event-flow::before, .event-node > i { display: none; }.event-chain__heading { grid-template-columns: 1fr; }.event-chain__heading > p { max-width: 600px; }.event-payload { grid-template-columns: 1fr; gap: 12px; } }
@media (max-width: 720px) { .immersive { --shell: calc(100vw - 36px); }.nav { height: 64px; }.nav__login { display: none; }.nav__cta { min-height: 34px; padding-inline: 12px; }.hero { min-height: 760px; }.hero-poster__image { object-position: 62% center; }.hero-wash { background: linear-gradient(0deg, rgba(2,9,13,.98) 8%, rgba(2,9,13,.76) 60%, rgba(2,9,13,.28)); }.hero-content { justify-content: flex-end; padding: 110px 0 80px; }.hero-title { font-size: clamp(48px, 14vw, 64px); }.hero-lead { font-size: 14px; }.hero-metrics { gap: 22px; margin-top: 38px; }.hero-metrics > div { min-width: 0; padding: 0 !important; border: 0; }.hero-metrics dt { font-size: 8px; }.hero-metrics dd { font-size: 19px; }.hero-metrics small { display: block; margin: 6px 0 0; }.scroll-cue { display: none; }.story-intro { display: block; min-height: auto; padding-block: 100px; }.story-intro__index { margin-bottom: 50px; }.story-intro h2 { font-size: 42px; }.story-intro__copy { margin-top: 30px; font-size: 14px; }.story-stage { top: 64px; height: 48svh; min-height: 340px; }.story-stage__topline { top: 18px; right: 18px; left: 18px; }.story-rail { display: none; }.story-content { margin-top: 0; }.story-step { min-height: auto; padding: 72px 18px; background: #02090d; }.story-step--right { justify-content: flex-start; }.story-card { width: 100%; padding: 30px 26px 34px; backdrop-filter: none; }.story-card h3 { font-size: 40px; }.story-card__copy { font-size: 14px; }.event-chain { padding-block: 100px; }.event-chain h2 { font-size: 45px; }.event-flow { grid-template-columns: repeat(2, 1fr); gap: 38px 0; margin-top: 55px; }.event-node strong { width: 76px; height: 76px; }.event-payload code { white-space: normal; }.handoff { min-height: 690px; }.handoff h2 { font-size: 54px; }footer .shell { align-items: flex-start; flex-direction: column; gap: 18px; }footer b { display: none; } }
/* Cinematic editorial pass: one visual focus, visible chapter boundaries, transform-only transitions. */
.immersive { --cyan: #76e8f5; --mint: #7cf0bd; --paper: #dfeae7; background: #02080b; }
.nav { height: 68px; border-color: rgba(151, 225, 235, .08); background: linear-gradient(180deg, rgba(2, 8, 11, .96), rgba(2, 8, 11, .78)); backdrop-filter: none; }
.nav__cta { border-radius: 999px; padding-inline: 18px; background: rgba(117, 229, 243, .95); }
.hero { isolation: isolate; min-height: 760px; }
.hero::after { content: ''; position: absolute; z-index: 4; right: 0; bottom: -1px; left: 0; height: 26%; pointer-events: none; background: linear-gradient(0deg, #061217 0%, rgba(6, 18, 23, .82) 25%, transparent 100%); }
.hero-wash { background: linear-gradient(90deg, rgba(2, 8, 11, .98) 0%, rgba(2, 8, 11, .86) 29%, rgba(2, 8, 11, .25) 58%, rgba(2, 8, 11, .08) 100%), linear-gradient(0deg, rgba(2, 8, 11, .68), transparent 46%, rgba(2, 8, 11, .44)); }
.hero-grid { opacity: .12; background-size: 112px 112px; }
.hero-content { padding-top: 44px; }
.hero-kicker { margin-bottom: 28px; }
.hero-title { max-width: 720px; font-size: clamp(62px, 5.55vw, 86px); line-height: .96; }
.hero-title em { background-image: linear-gradient(96deg, #77eaf5 0%, #c3f7f8 55%, #f5c19a 100%); }
.hero-lead { max-width: 525px; margin-top: 25px; line-height: 1.75; }
.hero-actions { margin-top: 30px; }
.hero-metrics { margin-top: 45px; }
.button { border-radius: 999px; }
.button--ghost { backdrop-filter: none; background: rgba(4, 16, 21, .58); }
.hero-coordinate { position: absolute; z-index: 7; right: 41px; bottom: 82px; display: flex; align-items: center; gap: 10px; color: rgba(151, 195, 202, .46); font: 650 8px/1 var(--font-display); letter-spacing: .16em; writing-mode: vertical-rl; }
.hero-coordinate i { width: 1px; height: 38px; background: rgba(111, 218, 232, .35); }
.scroll-cue { bottom: 34px; }

.chapter-strip { position: relative; z-index: 8; height: 116px; margin-top: -1px; color: #78939a; background: #061217; border-top: 1px solid rgba(111, 212, 227, .12); border-bottom: 1px solid rgba(111, 212, 227, .1); }
.chapter-strip__line { position: absolute; top: -1px; left: 0; width: 42%; height: 1px; transform-origin: left; background: linear-gradient(90deg, var(--cyan), transparent); box-shadow: 0 0 18px rgba(118, 232, 245, .24); }
.chapter-strip .shell { display: grid; grid-template-columns: 92px 1fr auto; align-items: center; height: 100%; }
.chapter-strip span { color: #dff9fb; font: 650 24px/1 var(--font-display); }
.chapter-strip strong, .chapter-strip small { font: 700 9px/1 var(--font-display); letter-spacing: .18em; }
.chapter-strip strong { color: #9cb5ba; }
.chapter-strip small { color: #3f5b62; }

.story-intro { position: relative; min-height: 82svh; padding-block: 150px 132px; grid-template-columns: 124px minmax(0, 1fr) 330px; background: transparent; }
.story-intro::before { content: ''; position: absolute; z-index: -1; top: 0; bottom: 0; left: 50%; width: 100vw; transform: translateX(-50%); background: radial-gradient(circle at 72% 28%, rgba(19, 70, 80, .23), transparent 34%), #061217; }
.story-intro__index { display: flex; align-items: center; align-self: start; gap: 13px; color: #46636a; }
.story-intro__index span { color: rgba(220, 247, 249, .95); font: 560 72px/.8 var(--font-display); letter-spacing: -.08em; }
.story-intro__index i { width: 28px; height: 1px; background: #4f727a; }
.story-intro h2 { max-width: 780px; margin-top: 25px; font-size: clamp(45px, 4.4vw, 65px); }
.story-intro__copy { align-self: center; margin: 0; padding-top: 20px; border-top: 1px solid rgba(118, 219, 233, .16); }
.story-intro__rule { grid-column: 1 / -1; display: grid; grid-template-columns: auto 1fr auto; align-items: center; gap: 18px; margin-top: 80px; color: #4f6a71; font: 650 8px/1 var(--font-display); letter-spacing: .17em; }
.story-intro__rule i { height: 1px; background: linear-gradient(90deg, rgba(105, 205, 220, .36), rgba(105, 205, 220, .05)); }
.story-intro__rule b { color: #779298; font-weight: inherit; }

.story { border-top: 1px solid rgba(112, 214, 230, .14); }
.story-stage { background: #01070a; }
.story-stage::after { content: ''; position: absolute; z-index: 3; inset: 24px; pointer-events: none; border: 1px solid rgba(150, 225, 235, .07); }
.story-stage__shade { z-index: 2; background: linear-gradient(90deg, rgba(1, 7, 10, .84) 0%, rgba(1, 7, 10, .16) 46%, rgba(1, 7, 10, .12) 100%), linear-gradient(0deg, rgba(1, 7, 10, .86), transparent 29%, transparent 73%, rgba(1, 7, 10, .5)); transition: background .8s cubic-bezier(.22, 1, .36, 1); }
.story--stage-1 .story-stage__shade, .story--stage-3 .story-stage__shade { background: linear-gradient(270deg, rgba(1, 7, 10, .87) 0%, rgba(1, 7, 10, .18) 47%, rgba(1, 7, 10, .1) 100%), linear-gradient(0deg, rgba(1, 7, 10, .86), transparent 29%, transparent 73%, rgba(1, 7, 10, .5)); }
.story-stage__tone { position: absolute; z-index: 2; inset: 0; pointer-events: none; opacity: .24; background: radial-gradient(circle at 28% 50%, rgba(40, 219, 233, .2), transparent 42%); transition: opacity .8s ease, background .8s ease; }
.story--stage-1 .story-stage__tone { background: radial-gradient(circle at 72% 48%, rgba(245, 175, 102, .16), transparent 40%); }
.story--stage-2 .story-stage__tone { background: radial-gradient(circle at 28% 52%, rgba(70, 141, 255, .17), transparent 42%); }
.story--stage-3 .story-stage__tone { background: radial-gradient(circle at 72% 52%, rgba(255, 101, 84, .18), transparent 42%); }
.story-stage__wipe { position: absolute; z-index: 3; top: 0; bottom: 0; left: -22%; width: 42%; pointer-events: none; opacity: 0; background: linear-gradient(90deg, transparent, rgba(181, 243, 248, .12), transparent); transform: skewX(-11deg); animation: chapter-wipe .9s cubic-bezier(.32, .72, 0, 1) both; }
.story-stage__topline { top: 93px; right: 52px; left: 52px; color: #78939a; }
.story-stage__topline b { font-variant-numeric: tabular-nums; }
.story-rail { right: 46px; }

.story-step { position: relative; padding-inline: max(7.2vw, calc((100vw - 1320px)/2)); }
.story-card { width: min(525px, 39vw); padding: 0; border: 0; background: transparent; box-shadow: none; backdrop-filter: none; }
.story-card::before { display: none; }
.story-card__header { display: flex; align-items: flex-end; justify-content: space-between; padding: 0 2px 15px 30px; border-bottom: 1px solid rgba(132, 217, 229, .25); }
.story-card__number { margin: 0; color: #f1fdff; font-size: 42px; font-weight: 520; letter-spacing: -.05em; }
.story-card__number span { margin-left: 5px; font-size: 9px; letter-spacing: .1em; }
.story-card__header .section-label { padding-bottom: 5px; }
.story-card__body { position: relative; padding: 28px 36px 32px 30px; border-left: 1px solid rgba(118, 226, 240, .38); background: linear-gradient(90deg, rgba(1, 8, 11, .9) 0%, rgba(1, 8, 11, .66) 66%, rgba(1, 8, 11, .05) 100%); }
.story-step--right .story-card__body { padding-right: 30px; padding-left: 36px; border-right: 1px solid rgba(118, 226, 240, .38); border-left: 0; background: linear-gradient(270deg, rgba(1, 8, 11, .9) 0%, rgba(1, 8, 11, .66) 66%, rgba(1, 8, 11, .05) 100%); }
.story-card h3 { margin: 0 0 21px; font-size: clamp(37px, 3vw, 48px); line-height: 1.08; }
.story-card__copy { max-width: 455px; line-height: 1.78; }
.story-card ul { display: flex; flex-wrap: wrap; gap: 8px 17px; margin-top: 25px; }
.story-card li { gap: 7px; color: #a9c3c8; font-size: 11px; letter-spacing: .02em; }
.story-card li i { width: 12px; }
.story-step__boundary { position: absolute; right: max(7.2vw, calc((100vw - 1320px)/2)); bottom: 42px; left: max(7.2vw, calc((100vw - 1320px)/2)); display: grid; grid-template-columns: auto 1fr auto; align-items: center; gap: 16px; color: rgba(127, 164, 171, .52); font: 650 8px/1 var(--font-display); letter-spacing: .17em; }
.story-step__boundary i { height: 1px; transform-origin: left; background: linear-gradient(90deg, rgba(102, 208, 223, .38), rgba(102, 208, 223, .04)); }
.story-step__boundary b { color: rgba(190, 224, 228, .58); font-weight: inherit; }

.chapter-divider { position: relative; min-height: 62svh; overflow: hidden; color: #ecfbfc; background: radial-gradient(circle at 72% 50%, rgba(26, 91, 103, .32), transparent 36%), linear-gradient(180deg, #02090d, #081a20); border-top: 1px solid rgba(115, 216, 231, .12); border-bottom: 1px solid rgba(115, 216, 231, .12); }
.chapter-divider::after { content: ''; position: absolute; right: -8vw; bottom: -18vw; width: 55vw; height: 55vw; border: 1px solid rgba(119, 226, 240, .07); border-radius: 50%; box-shadow: 0 0 0 7vw rgba(119, 226, 240, .025), 0 0 0 15vw rgba(119, 226, 240, .018); }
.chapter-divider__inner { position: relative; z-index: 1; display: flex; align-items: flex-start; justify-content: center; flex-direction: column; min-height: 62svh; padding-block: 100px; }
.chapter-divider__index { position: absolute; top: 50%; right: 0; color: rgba(170, 233, 238, .06); font: 520 clamp(220px, 28vw, 430px)/.75 var(--font-display); letter-spacing: -.1em; transform: translateY(-50%); }
.chapter-divider h2 { max-width: 760px; margin: 22px 0 0; font: 650 clamp(52px, 5.7vw, 83px)/1.01 var(--font-display); letter-spacing: -.045em; }
.chapter-divider h2 em { color: #81e8f2; font-style: normal; }
.chapter-divider__foot { display: flex; align-items: center; gap: 13px; margin-top: 52px; color: #648188; font: 650 9px/1 var(--font-display); letter-spacing: .16em; }
.chapter-divider__foot i { width: 32px; height: 1px; background: #34555d; }

.event-chain { position: relative; padding: 140px 0 155px; color: #0a171a; background: var(--paper); }
.event-chain::before { content: ''; position: absolute; top: 0; right: 0; left: 0; height: 1px; background: linear-gradient(90deg, transparent, rgba(22, 74, 81, .35), transparent); }
.event-chain .section-label { color: #177987; }
.event-chain__heading { grid-template-columns: minmax(0, 1fr) 390px; align-items: center; }
.event-chain h2 { color: #081619; font-size: clamp(50px, 5.4vw, 78px); }
.event-chain__heading > p { color: #4e6365; line-height: 1.85; }
.event-chain__heading > p strong { display: block; margin-bottom: 12px; color: #10282c; font: 650 13px/1 var(--font-display); }
.event-flow { gap: 0; margin-top: 78px; border-top: 1px solid rgba(23, 62, 67, .2); }
.event-flow::before { display: none; }
.event-node { align-items: flex-start; min-height: 155px; padding: 19px 17px 0; border-right: 1px solid rgba(23, 62, 67, .12); text-align: left; }
.event-node:first-child { border-left: 1px solid rgba(23, 62, 67, .12); }
.event-node::before { content: ''; position: absolute; top: -4px; left: 16px; width: 7px; height: 7px; border-radius: 50%; background: #147e8b; box-shadow: 0 0 0 5px rgba(20, 126, 139, .1); }
.event-node > span { color: #658083; font-size: 8px; }
.event-node strong { display: block; width: auto; height: auto; margin: 35px 0 0; border: 0; border-radius: 0; color: #0a2024; background: transparent; box-shadow: none; font-size: 12px; }
.event-node small { margin-top: 12px; color: #64787a; }
.event-node > i { display: none; }
.event-payload { grid-template-columns: 240px 1fr; margin-top: 36px; border: 0; color: #a9c8cc; background: #0b2227; box-shadow: 0 22px 65px rgba(14, 42, 47, .13); }
.event-payload > div { color: #78999e; }
.event-payload code { color: #b5d1d4; }

.handoff { min-height: 780px; height: 94svh; border-top: 1px solid rgba(110, 214, 229, .14); background: #01070a; }
.handoff::before { content: ''; position: absolute; z-index: 4; top: 0; right: 0; left: 0; height: 22%; pointer-events: none; background: linear-gradient(180deg, rgba(2, 9, 13, .92), transparent); }
.handoff__shade { background: linear-gradient(90deg, rgba(2, 8, 11, .98), rgba(2, 8, 11, .7) 45%, rgba(2, 8, 11, .12) 75%), linear-gradient(0deg, rgba(2, 8, 11, .83), transparent 54%); }
.handoff__chapter { position: absolute; z-index: 5; top: 100px; right: 48px; display: flex; align-items: center; gap: 14px; color: #789198; font: 650 8px/1 var(--font-display); letter-spacing: .17em; }
.handoff__chapter span { color: #daf6f8; font-size: 18px; letter-spacing: 0; }
.handoff__chapter i { width: 42px; height: 1px; background: #45666d; }
.handoff h2 { max-width: 720px; font-size: clamp(54px, 5.7vw, 84px); }

@keyframes chapter-wipe {
  0% { opacity: 0; transform: translateX(-80vw) skewX(-11deg); }
  28% { opacity: .9; }
  100% { opacity: 0; transform: translateX(145vw) skewX(-11deg); }
}

@media (max-width: 1050px) {
  .chapter-strip .shell { grid-template-columns: 66px 1fr; }
  .chapter-strip small { display: none; }
  .story-intro { grid-template-columns: 96px 1fr; }
  .story-intro__copy { grid-column: 2; }
  .story-card { width: min(480px, 52vw); }
  .event-flow { grid-template-columns: repeat(4, 1fr); border-top: 0; }
  .event-node { border-top: 1px solid rgba(23, 62, 67, .2); }
  .event-node::before { top: -4px; }
}

@media (max-width: 720px) {
  .hero-coordinate { display: none; }
  .hero-content { padding-bottom: 74px; }
  .hero-title { font-size: clamp(48px, 13.6vw, 61px); }
  .hero-actions { flex-wrap: wrap; }
  .hero-metrics { gap: 20px; }
  .chapter-strip { height: 86px; }
  .chapter-strip .shell { grid-template-columns: 46px 1fr; }
  .chapter-strip span { font-size: 17px; }
  .chapter-strip strong { font-size: 7px; }
  .story-intro { display: grid; grid-template-columns: 1fr; min-height: auto; padding-block: 92px; }
  .story-intro__index { margin: 0; }
  .story-intro__index span { font-size: 56px; }
  .story-intro h2 { font-size: 37px; line-height: 1.14; letter-spacing: -.025em; }
  .story-intro__copy { grid-column: 1; }
  .story-intro__rule { grid-column: 1; margin-top: 28px; }
  .story-intro__rule b { display: none; }
  .story-stage::after { inset: 10px; }
  .story-stage__topline { top: 16px; right: 16px; left: 16px; }
  .story-step { padding: 70px 18px 86px; background: #02090d; }
  .story-card { width: 100%; }
  .story-card__header { padding-left: 20px; }
  .story-card__body, .story-step--right .story-card__body { padding: 26px 22px 30px 20px; border-right: 0; border-left: 1px solid rgba(118, 226, 240, .38); background: linear-gradient(90deg, rgba(1, 8, 11, .94), rgba(1, 8, 11, .7)); }
  .story-card h3 { font-size: 37px; }
  .story-step__boundary { right: 18px; bottom: 34px; left: 18px; }
  .chapter-divider, .chapter-divider__inner { min-height: 570px; }
  .chapter-divider__index { top: 22%; right: -10px; font-size: 190px; }
  .chapter-divider h2 { font-size: 49px; }
  .event-chain { padding-block: 94px 105px; }
  .event-chain__heading { grid-template-columns: 1fr; }
  .event-chain h2 { font-size: 50px; }
  .event-flow { grid-template-columns: repeat(2, 1fr); }
  .event-node { min-height: 132px; }
  .event-payload { grid-template-columns: 1fr; }
  .handoff__chapter { top: 88px; right: 18px; }
}

@media (prefers-reduced-motion: reduce) {
  .story-stage__wipe { display: none; }
  .hero-poster__image, .hero-content, .story-card, .handoff > img { transform: none !important; }
}
</style>
