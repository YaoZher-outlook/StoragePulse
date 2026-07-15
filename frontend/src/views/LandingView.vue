<script setup lang="ts">
import { onBeforeUnmount, onMounted, ref } from 'vue'
import { ArrowRight, DataAnalysis, Lightning, VideoPlay } from '@element-plus/icons-vue'
import gsap from 'gsap'
import { ScrollTrigger } from 'gsap/ScrollTrigger'
import BrandMark from '@/components/common/BrandMark.vue'
import FrameSequence from '@/components/narrative/FrameSequence.vue'
import WarehouseScene from '@/components/warehouse/WarehouseScene.vue'

gsap.registerPlugin(ScrollTrigger)
const landing = ref<HTMLElement>()
const frameSequence = ref<InstanceType<typeof FrameSequence>>()
const storyStage = ref(0)
const frameBaseUrl = import.meta.env.VITE_FRAME_BASE_URL ?? '/frames/'
let context: gsap.Context | undefined

const capabilities = [
  { value: '< 120ms', label: '事件端到端延迟' },
  { value: '99.92%', label: '库存账实一致率' },
  { value: '1,564', label: '小时任务吞吐' },
  { value: '24 / 7', label: '数字孪生在线' },
]

onMounted(() => {
  context = gsap.context(() => {
    gsap.from('.hero__eyebrow, .hero h1, .hero__lead, .hero__actions, .hero__stats', {
      y: 28, opacity: 0, duration: .75, stagger: .09, ease: 'power3.out',
    })
    gsap.from('.hero__visual', { x: 70, opacity: 0, duration: 1.1, ease: 'power3.out' })
    document.querySelectorAll<HTMLElement>('.story-step').forEach((step, index) => {
      ScrollTrigger.create({
        trigger: step,
        start: 'top 58%',
        end: 'bottom 42%',
        onEnter: () => (storyStage.value = index),
        onEnterBack: () => (storyStage.value = index),
      })
      gsap.from(step.children, {
        y: 32, opacity: .2, stagger: .07,
        scrollTrigger: { trigger: step, start: 'top 75%', end: 'top 48%', scrub: .55 },
      })
    })
    ScrollTrigger.create({
      trigger: '.story',
      start: 'top bottom',
      end: 'bottom top',
      scrub: .2,
      onUpdate: (self) => frameSequence.value?.setProgress(self.progress),
    })
  }, landing.value)
})
onBeforeUnmount(() => context?.revert())
</script>

<template>
  <div ref="landing" class="landing">
    <header class="landing-nav">
      <RouterLink to="/" aria-label="返回首页"><BrandMark /></RouterLink>
      <nav><a href="#system">系统能力</a><a href="#story">业务流程</a><a href="#architecture">技术架构</a></nav>
      <div class="landing-nav__actions"><RouterLink class="text-link" to="/login">登录</RouterLink><RouterLink class="nav-cta" to="/login">进入控制台 <ArrowRight /></RouterLink></div>
    </header>

    <main>
      <section class="hero">
        <div class="hero__copy">
          <p class="hero__eyebrow"><span>WAREHOUSE OS / 2026</span> 让仓库拥有可感知的数字生命</p>
          <h1>看见流动，<br /><em>预见效率。</em></h1>
          <p class="hero__lead">StoragePulse 将设备、库存与任务映射为实时数字孪生，让每一次搬运都可观测、可追溯、可优化。</p>
          <div class="hero__actions">
            <RouterLink class="button button--primary" to="/login">启动数字孪生 <ArrowRight /></RouterLink>
            <a class="button button--ghost" href="#story"><VideoPlay /> 查看运作方式</a>
          </div>
          <div class="hero__stats">
            <div><strong>5</strong><span>在线 AGV</span></div><div><strong>24</strong><span>智能库位组</span></div><div><strong>184</strong><span>事件 / 分钟</span></div>
          </div>
        </div>
        <div class="hero__visual">
          <WarehouseScene :interactive="false" transparent />
          <div class="floating-card floating-card--top"><i /><span><small>NETWORK STATUS</small>数据链路稳定</span><b>ONLINE</b></div>
          <div class="floating-card floating-card--bottom"><DataAnalysis /><span><small>LIVE THROUGHPUT</small><strong>1,564</strong> 件 / 小时</span></div>
        </div>
      </section>

      <section id="system" class="capability-strip">
        <div v-for="item in capabilities" :key="item.label"><strong>{{ item.value }}</strong><span>{{ item.label }}</span></div>
      </section>

      <section id="story" class="story">
        <div class="story__visual">
          <FrameSequence ref="frameSequence" :base-url="frameBaseUrl" :frame-count="48" show-capture />
          <div class="story__stage">0{{ storyStage + 1 }} <span>/ 03</span></div>
        </div>
        <div class="story__copy">
          <article class="story-step">
            <span>01 / SENSE</span><h2>每一台设备，<br />都在实时发声。</h2>
            <p>AGV 位置、电量、速度与任务状态通过 WebSocket 持续抵达。不是刷新页面，而是仓库主动告诉你正在发生什么。</p>
            <ul><li>亚秒级位置同步</li><li>断线指数退避重连</li><li>边缘事件流接入</li></ul>
          </article>
          <article class="story-step">
            <span>02 / THINK</span><h2>数据流动起来，<br />决策才有速度。</h2>
            <p>任务事件进入流式通道，热点状态驻留缓存，业务事实沉淀数据库。每层技术都对应清晰职责。</p>
            <ul><li>Kafka 任务事件总线</li><li>Redis 热状态与排行</li><li>MySQL 业务事实存储</li></ul>
          </article>
          <article class="story-step">
            <span>03 / ACT</span><h2>从发现异常，<br />到调度下一步。</h2>
            <p>数字孪生不止展示：告警处理、任务改派、回充调度可以从同一界面完成，并留下完整审计轨迹。</p>
            <ul><li>异常聚合与确认</li><li>AGV 智能改派</li><li>全链路历史追溯</li></ul>
          </article>
        </div>
      </section>

      <section id="architecture" class="architecture">
        <div><p class="section-kicker">BUILT FOR REALTIME</p><h2>不是堆技术，<br />而是一条完整的数据脉搏。</h2></div>
        <div class="architecture__flow">
          <article><span>01</span><Lightning /><strong>采集层</strong><p>设备模拟器 · RFID · PLC</p></article>
          <i />
          <article><span>02</span><DataAnalysis /><strong>事件与缓存</strong><p>Kafka · Redis · WebSocket</p></article>
          <i />
          <article><span>03</span><VideoPlay /><strong>数字孪生</strong><p>Vue · TresJS · GSAP</p></article>
        </div>
      </section>

      <section class="landing-cta">
        <div><p>READY TO SEE THE PULSE?</p><h2>现在，走进正在运行的仓库。</h2></div>
        <RouterLink class="button button--light" to="/login">进入运营驾驶舱 <ArrowRight /></RouterLink>
      </section>
    </main>

    <footer><BrandMark inverted /><p>实习课展示项目 · Digital Twin Warehouse OS</p><span>© 2026 STORAGEPULSE</span></footer>
  </div>
</template>

<style scoped>
.landing { overflow: clip; color: #14333d; background: #f3f5f2; }
.landing-nav { position: absolute; z-index: 20; inset: 0 0 auto; display: flex; align-items: center; justify-content: space-between; max-width: 1440px; height: 86px; margin: auto; padding: 0 5vw; }
.landing-nav > a { text-decoration: none; }
.landing-nav nav { display: flex; gap: 32px; }
.landing-nav nav a, .text-link { color: #496269; font-size: 12px; font-weight: 580; text-decoration: none; }
.landing-nav__actions { display: flex; align-items: center; gap: 22px; }
.nav-cta { display: inline-flex; align-items: center; gap: 8px; padding: 11px 15px; color: #effcff; border-radius: 9px; background: #12323c; font-size: 11px; font-weight: 650; text-decoration: none; }
.nav-cta svg { width: 13px; }
.hero { display: grid; grid-template-columns: minmax(420px, .85fr) minmax(520px, 1.15fr); min-height: 770px; max-width: 1440px; margin: auto; padding: 125px 4vw 38px 7vw; }
.hero__copy { position: relative; z-index: 3; align-self: center; max-width: 590px; padding-bottom: 30px; }
.hero__eyebrow { display: flex; align-items: center; gap: 12px; margin: 0 0 29px; color: #587079; font-size: 10px; letter-spacing: .06em; }
.hero__eyebrow span { padding: 7px 9px; color: #156e81; border: 1px solid #acd1d8; border-radius: 5px; font: 700 8px/1 var(--font-display); letter-spacing: .13em; }
.hero h1 { margin: 0; color: #12313b; font: 720 clamp(55px, 6.1vw, 94px)/.96 var(--font-display); letter-spacing: -.07em; }
.hero h1 em { color: #e6793f; font-style: normal; }
.hero__lead { max-width: 470px; margin: 27px 0 0; color: #62777e; font-size: 15px; line-height: 1.85; }
.hero__actions { display: flex; gap: 12px; margin-top: 32px; }
.button { display: inline-flex; align-items: center; justify-content: center; gap: 10px; min-height: 47px; padding: 0 18px; border-radius: 9px; font-size: 12px; font-weight: 650; text-decoration: none; transition: transform .2s ease, box-shadow .2s ease; }
.button:hover { transform: translateY(-2px); }
.button svg { width: 15px; }
.button--primary { color: #edfaff; background: #143640; box-shadow: 0 14px 30px rgba(20,54,64,.16); }
.button--ghost { color: #34535c; border: 1px solid #c9d5d5; background: rgba(255,255,255,.35); }
.hero__stats { display: flex; gap: 34px; margin-top: 43px; padding-top: 23px; border-top: 1px solid #d2dcda; }
.hero__stats div { display: grid; gap: 5px; }
.hero__stats strong { font: 700 20px/1 var(--font-display); }
.hero__stats span { color: #71858a; font-size: 10px; }
.hero__visual { position: relative; min-height: 590px; margin: 10px -5vw 0 -4vw; border-radius: 48% 0 0 48%; background: radial-gradient(circle at 48% 48%, #e6eeec 0, #c8dbdc 46%, #aac8ce 100%); }
.hero__visual::before { content: ''; position: absolute; z-index: 0; inset: 6% 5% 6% 12%; border: 1px solid rgba(28,88,102,.18); border-radius: 50%; }
.hero__visual :deep(.warehouse-scene) { min-height: 590px; }
.floating-card { position: absolute; z-index: 4; display: flex; align-items: center; gap: 10px; padding: 12px 14px; color: #17333c; border: 1px solid rgba(30,82,94,.16); border-radius: 11px; background: rgba(248,252,251,.78); box-shadow: 0 18px 50px rgba(27,62,70,.12); backdrop-filter: blur(12px); }
.floating-card--top { top: 12%; left: 8%; }
.floating-card--bottom { right: 7%; bottom: 15%; }
.floating-card i { width: 8px; height: 8px; border-radius: 50%; background: #2fc48b; box-shadow: 0 0 9px #2fc48b; }
.floating-card svg { width: 18px; color: #e6793f; }
.floating-card span { display: grid; gap: 4px; font-size: 10px; }
.floating-card small { color: #71858a; font: 700 7px/1 var(--font-display); letter-spacing: .12em; }
.floating-card b { margin-left: 14px; color: #20956d; font: 700 8px/1 var(--font-display); }
.floating-card strong { margin-right: 3px; font: 700 18px/1 var(--font-display); }
.capability-strip { display: grid; grid-template-columns: repeat(4, 1fr); max-width: 1240px; margin: 15px auto 0; border-block: 1px solid #ccd9d7; }
.capability-strip div { display: grid; gap: 8px; padding: 28px 38px; border-right: 1px solid #ccd9d7; }
.capability-strip div:last-child { border: 0; }
.capability-strip strong { font: 680 25px/1 var(--font-display); letter-spacing: -.03em; }
.capability-strip span { color: #71858a; font-size: 10px; }
.story { display: grid; grid-template-columns: 1.06fr .94fr; gap: 7vw; max-width: 1320px; margin: 130px auto; padding: 0 5vw; }
.story__visual { position: sticky; top: 9vh; height: 82vh; min-height: 520px; border-radius: 22px; overflow: hidden; box-shadow: 0 28px 80px rgba(26,62,69,.16); }
.story__stage { position: absolute; z-index: 3; top: 18px; right: 20px; color: #173943; font: 700 17px/1 var(--font-display); }
.story__stage span { color: #70888e; font-size: 9px; }
.story__copy { min-width: 0; }
.story-step { display: flex; flex-direction: column; justify-content: center; min-height: 82vh; padding: 40px 0; }
.story-step > span, .section-kicker { color: #e6793f; font: 700 9px/1 var(--font-display); letter-spacing: .18em; }
.story-step h2, .architecture h2 { margin: 20px 0 25px; color: #15353e; font: 690 clamp(38px, 4vw, 57px)/1.08 var(--font-display); letter-spacing: -.055em; }
.story-step p { max-width: 480px; color: #60767d; font-size: 14px; line-height: 1.9; }
.story-step ul { display: grid; gap: 12px; margin: 23px 0 0; padding: 0; list-style: none; }
.story-step li { display: flex; align-items: center; gap: 10px; color: #35535b; font-size: 11px; }
.story-step li::before { content: ''; width: 18px; height: 1px; background: #e6793f; }
.architecture { padding: 120px max(5vw, calc((100vw - 1180px)/2)); color: #e9f8fb; background: #0b1c24; }
.architecture > div:first-child { max-width: 640px; }
.architecture h2 { color: #effcff; }
.architecture__flow { display: grid; grid-template-columns: 1fr 54px 1fr 54px 1fr; align-items: center; margin-top: 65px; }
.architecture__flow > i { height: 1px; background: repeating-linear-gradient(90deg, #31505a 0 5px, transparent 5px 10px); }
.architecture article { position: relative; display: grid; gap: 10px; min-height: 190px; padding: 28px; border: 1px solid #23404a; border-radius: 15px; background: #10262f; }
.architecture article > span { position: absolute; top: 18px; right: 20px; color: #42606a; font: 700 10px/1 var(--font-display); }
.architecture article svg { width: 25px; color: #55d7ee; }
.architecture article strong { margin-top: 15px; font: 650 19px/1 var(--font-display); }
.architecture article p { margin: 0; color: #79949e; font-size: 11px; }
.landing-cta { display: flex; align-items: center; justify-content: space-between; padding: 70px max(6vw, calc((100vw - 1180px)/2)); color: #f7fcff; background: #e77a40; }
.landing-cta p { margin: 0 0 9px; font: 700 8px/1 var(--font-display); letter-spacing: .18em; }
.landing-cta h2 { margin: 0; font: 650 clamp(27px, 3.2vw, 44px)/1.1 var(--font-display); letter-spacing: -.045em; }
.button--light { color: #14333d; background: #f7fcfb; }
footer { display: flex; align-items: center; justify-content: space-between; padding: 35px max(5vw, calc((100vw - 1240px)/2)); color: #6d8993; background: #07171e; font-size: 9px; }
footer p { margin: 0; }
footer span { font-family: var(--font-display); letter-spacing: .12em; }
@media (max-width: 1000px) {
  .landing-nav nav { display: none; }
  .hero { grid-template-columns: 1fr; padding: 135px 6vw 40px; }
  .hero__copy { max-width: 680px; }
  .hero__visual { min-height: 500px; margin: 10px -6vw 0; border-radius: 30% 0 0 30%; }
  .hero__visual :deep(.warehouse-scene) { min-height: 500px; }
  .story { gap: 4vw; }
  .architecture__flow { grid-template-columns: 1fr; gap: 15px; }
  .architecture__flow > i { width: 1px; height: 18px; margin-left: 50%; }
}
@media (max-width: 720px) {
  .landing-nav { padding: 0 5vw; }
  .landing-nav .text-link { display: none; }
  .hero { min-height: auto; padding-top: 120px; }
  .hero h1 { font-size: 58px; }
  .hero__visual, .hero__visual :deep(.warehouse-scene) { min-height: 390px; }
  .floating-card--top { display: none; }
  .capability-strip { grid-template-columns: 1fr 1fr; margin-inline: 5vw; }
  .capability-strip div { padding: 22px; border-bottom: 1px solid #ccd9d7; }
  .story { display: block; margin-block: 80px; }
  .story__visual { top: 75px; height: 46vh; min-height: 340px; }
  .story-step { min-height: 70vh; padding-top: 35vh; }
  .landing-cta { align-items: flex-start; flex-direction: column; gap: 28px; }
  footer { gap: 22px; flex-wrap: wrap; }
}
</style>
