import { chromium } from 'playwright-core'

const baseUrl = process.env.QA_BASE_URL ?? 'http://127.0.0.1:5173'
const edge = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'
const browser = await chromium.launch({
  executablePath: edge,
  headless: true,
  args: ['--disable-gpu', '--no-first-run'],
})
const page = await browser.newPage({ viewport: { width: 1600, height: 900 } })
const sequence = page.locator('.frame-sequence')
const pageErrors = []
const useComponentHarness = process.env.QA_COMPONENT_HARNESS === '1'

page.on('pageerror', (error) => pageErrors.push(error.message))

await page.addInitScript(() => {
  const audit = { calls: [], invalidAlpha: false }
  Object.defineProperty(window, '__frameDrawAudit', { value: audit })
  const original = CanvasRenderingContext2D.prototype.drawImage
  CanvasRenderingContext2D.prototype.drawImage = function (...args) {
    if (this.canvas?.closest?.('.frame-sequence')) {
      audit.calls.push({ time: performance.now(), alpha: this.globalAlpha })
      if (this.globalAlpha !== 1) audit.invalidAlpha = true
    }
    return original.apply(this, args)
  }
})

async function snapshot(elapsedMs) {
  return sequence.evaluate((element, elapsed) => ({
    elapsed,
    frame: Number(element.dataset.frame),
    target: Number(element.dataset.targetFrame),
    position: Number(element.dataset.position),
    gliding: element.dataset.gliding === 'true',
    cacheSize: Number(element.dataset.cacheSize),
    releaseTime: Number(element.dataset.releaseTime),
    coastOrigin: Number(element.dataset.coastOrigin),
    coastDistance: Number(element.dataset.coastDistance),
    renderMode: element.dataset.renderMode,
    momentumSource: element.dataset.momentumSource,
  }), elapsedMs)
}

function assert(condition, message) {
  if (!condition) throw new Error(message)
}

async function mountComponentHarness() {
  await page.evaluate(async () => {
    document.body.innerHTML = '<div id="momentum-qa-root"></div>'
    document.body.style.margin = '0'
    document.body.style.background = '#041117'
    const { createApp, h, nextTick, onMounted, ref } = await import('/@id/vue')
    const FrameSequence = (await import('/src/components/narrative/FrameSequence.vue')).default
    const sequenceRef = ref()
    const update = () => {
      const maximum = Math.max(1, document.documentElement.scrollHeight - window.innerHeight)
      sequenceRef.value?.setProgress(window.scrollY / maximum)
    }
    createApp({
      setup() {
        onMounted(() => {
          window.addEventListener('scroll', update, { passive: true })
          update()
        })
        return () => h('section', { id: 'story', style: 'height:220vh' }, [
          h('div', { style: 'position:sticky;top:0;width:100%;height:100vh' }, [
            h(FrameSequence, { ref: sequenceRef, baseUrl: '/frames/', frameCount: 48 }),
          ]),
        ])
      },
    }).mount('#momentum-qa-root')
    await nextTick()
  })
  // Ignore the host application's missing-route error when explicitly using
  // this isolated component surface; subsequent errors remain test failures.
  pageErrors.length = 0
}

async function wheelBurst(deltas) {
  await page.mouse.move(800, 450)
  for (const delta of deltas) {
    await page.mouse.wheel(0, delta)
    await page.waitForTimeout(24)
  }
}

async function sampleRelease(durationMs = 650) {
  const startedAt = Date.now()
  const samples = [await snapshot(0)]
  while (Date.now() - startedAt < durationMs) {
    await page.waitForTimeout(16)
    samples.push(await snapshot(Date.now() - startedAt))
  }
  return samples
}

function verifyCoast(samples, direction, label) {
  const release = samples[0]
  const coast = samples.filter((sample) => sample.gliding)
  const settled = samples.at(-1)
  const externalMomentum = release.momentumSource === 'smooth-scroll'
  assert(coast.length >= 12, `${label}: COASTING was not visible for long enough (${coast.length} samples).`)

  const first = coast[0]
  const last = coast.at(-1)
  const durationAfterRelease = last.elapsed
  assert(durationAfterRelease >= 300, `${label}: coast ended too soon after wheel release (${durationAfterRelease}ms).`)
  assert(durationAfterRelease <= (externalMomentum ? 1_050 : 520), `${label}: coast lasted too long after wheel release (${durationAfterRelease}ms).`)

  for (let index = 1; index < coast.length; index += 1) {
    const movement = coast[index].position - coast[index - 1].position
    assert(direction * movement >= -0.001, `${label}: direction reversed at ${coast[index].elapsed}ms.`)
  }

  const distance = direction * (settled.position - release.position)
  const renderedDistance = direction * (settled.frame - release.frame)
  assert(distance >= (externalMomentum ? 3.45 : 3.95), `${label}: physical coast was not visibly long enough (${distance.toFixed(2)}).`)
  assert(distance <= (externalMomentum ? 10.05 : 8.05), `${label}: physical coast exceeded its budget (${distance.toFixed(2)}).`)
  assert(renderedDistance >= (externalMomentum ? 3 : 4), `${label}: too few discrete images were visibly advanced (${renderedDistance}).`)
  assert(renderedDistance <= (externalMomentum ? 10 : 8), `${label}: too many discrete images were visibly advanced (${renderedDistance}).`)
  assert(settled.gliding === false, `${label}: sequence did not settle.`)
  assert(direction * (settled.position - last.position) >= -0.001, `${label}: sequence sprang back after friction ended.`)

  const distinctFrames = [...new Set(coast.map((sample) => sample.frame))]
  assert(distinctFrames.length >= 4, `${label}: decoded rendering skipped the coast (${distinctFrames.join(', ')}).`)
  return { release, first, last, settled, distance, distinctFrames }
}

try {
  await page.emulateMedia({ reducedMotion: 'no-preference' })
  await page.goto(baseUrl, { waitUntil: 'networkidle' })
  if (useComponentHarness) await mountComponentHarness()
  await page.evaluate(() => {
    document.documentElement.style.scrollBehavior = 'auto'
    const story = document.querySelector('#story')
    if (!story) throw new Error('Story section was not found.')
    window.scrollTo(0, story.getBoundingClientRect().top + window.scrollY + 150)
  })
  await page.waitForTimeout(900)
  await sequence.waitFor({ state: 'visible' })

  const before = await snapshot(-1)
  await wheelBurst([120, 140, 160])
  const forwardSamples = await sampleRelease(before.momentumSource === 'smooth-scroll' ? 1_100 : 650)
  const forward = verifyCoast(forwardSamples, 1, 'forward wheel')
  assert(forward.release.target > before.target, `Forward wheel did not move ScrollTrigger (${before.target} -> ${forward.release.target}).`)

  await wheelBurst([-110, -135, -155])
  const backwardSamples = await sampleRelease(before.momentumSource === 'smooth-scroll' ? 1_100 : 650)
  const backward = verifyCoast(backwardSamples, -1, 'reverse wheel')
  assert(backward.release.target < forward.settled.target, 'Reverse wheel did not reverse the raw scroll target.')

  const presentation = await sequence.evaluate((element) => {
    const canvas = element.querySelector('canvas')
    const style = getComputedStyle(canvas)
    const audit = window.__frameDrawAudit
    return {
      filter: style.filter,
      opacity: style.opacity,
      mixBlendMode: style.mixBlendMode,
      renderMode: element.dataset.renderMode,
      drawCalls: audit.calls.length,
      invalidAlpha: audit.invalidAlpha,
    }
  })
  assert(presentation.renderMode === 'discrete', `Unexpected render mode: ${presentation.renderMode}.`)
  assert(presentation.filter === 'none', `Canvas applies a filter (${presentation.filter}).`)
  assert(presentation.opacity === '1', `Canvas opacity is ${presentation.opacity}.`)
  assert(presentation.mixBlendMode === 'normal', `Canvas blend mode is ${presentation.mixBlendMode}.`)
  assert(presentation.invalidAlpha === false, 'At least one real frame was alpha blended with another frame.')
  assert(presentation.drawCalls > 8, `Too few decoded frame draws were observed (${presentation.drawCalls}).`)
  assert(forward.settled.cacheSize <= 20 && backward.settled.cacheSize <= 20, 'Decoded bitmap LRU exceeded 20 frames.')
  assert(pageErrors.length === 0, `Page errors: ${pageErrors.join(' | ')}`)

  process.stdout.write([
    'Native wheel momentum QA passed.',
    `forward ${forward.release.frame} -> ${forward.settled.frame} (${forward.distance.toFixed(2)} frames)`,
    `reverse ${backward.release.frame} -> ${backward.settled.frame} (${backward.distance.toFixed(2)} frames)`,
    `release window ${forward.last.elapsed}ms / ${backward.last.elapsed}ms`,
    `decoded draws ${presentation.drawCalls}`,
    `momentum ${before.momentumSource}`,
    useComponentHarness ? 'surface isolated component' : 'surface landing integration',
  ].join(' | ') + '\n')
} finally {
  await browser.close()
}
