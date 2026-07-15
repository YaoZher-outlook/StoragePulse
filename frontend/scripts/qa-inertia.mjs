import { chromium } from 'playwright-core'

const baseUrl = process.env.QA_BASE_URL ?? 'http://127.0.0.1:5173'
const edge = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'
const browser = await chromium.launch({ executablePath: edge, headless: true, args: ['--disable-gpu', '--no-first-run'] })
const page = await browser.newPage({ viewport: { width: 1600, height: 900 } })

try {
  await page.goto(baseUrl, { waitUntil: 'networkidle' })
  await page.evaluate(() => {
    document.documentElement.style.scrollBehavior = 'auto'
    const story = document.querySelector('#story')
    if (!story) throw new Error('Story section was not found.')
    window.scrollTo(0, story.getBoundingClientRect().top + window.scrollY + 120)
  })
  await page.waitForTimeout(900)
  const before = await page.locator('.frame-sequence').evaluate((element) => ({ ...element.dataset }))
  await page.evaluate(() => window.scrollBy(0, 760))
  await page.waitForTimeout(35)
  const immediate = await page.locator('.frame-sequence').evaluate((element) => ({ ...element.dataset }))
  const samples = []
  for (let index = 0; index < 9; index += 1) {
    await page.waitForTimeout(80)
    samples.push(await page.locator('.frame-sequence').evaluate((element) => Number(element.dataset.frame)))
  }
  await page.waitForTimeout(900)
  const settled = await page.locator('.frame-sequence').evaluate((element) => ({ ...element.dataset }))

  const beforeTarget = Number(before.targetFrame)
  const immediateFrame = Number(immediate.frame)
  const immediateTarget = Number(immediate.targetFrame)
  const uniqueFrames = new Set(samples)
  if (!(immediateTarget > beforeTarget)) throw new Error('Wheel input did not advance the target frame.')
  if (!(immediateFrame < immediateTarget)) throw new Error('Frame jumped directly to the target; inertia was not observed.')
  if (uniqueFrames.size < 3) throw new Error(`Expected a multi-frame coast, observed ${uniqueFrames.size} distinct frame(s).`)
  if (Math.abs(Number(settled.frame) - Number(settled.targetFrame)) > 1 || settled.gliding !== 'false') {
    throw new Error(`Sequence did not settle: frame=${settled.frame}, target=${settled.targetFrame}, gliding=${settled.gliding}`)
  }
  process.stdout.write(`Inertia QA passed: ${beforeTarget} → ${immediateTarget}, coast samples ${samples.join(', ')}.\n`)
} finally {
  await browser.close()
}
