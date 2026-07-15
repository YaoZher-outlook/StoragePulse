import path from 'node:path'
import process from 'node:process'
import { chromium } from 'playwright-core'

const edge = 'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe'
const baseUrl = process.env.QA_BASE_URL ?? 'http://127.0.0.1:5173'
const outputDir = process.env.QA_OUTPUT_DIR ?? path.resolve('visual-qa')
const browser = await chromium.launch({ executablePath: edge, headless: true, args: ['--disable-gpu', '--no-first-run'] })
const page = await browser.newPage({ viewport: { width: 1600, height: 900 }, deviceScaleFactor: 1 })
const browserErrors = []
page.on('pageerror', (error) => browserErrors.push(error.message))

await page.goto(baseUrl, { waitUntil: 'networkidle' })
await page.waitForTimeout(2500)
await page.screenshot({ path: path.join(outputDir, 'landing.png') })

await page.evaluate(() => {
  const story = document.querySelector('#story')
  if (story) window.scrollTo({ top: story.getBoundingClientRect().top + window.scrollY + window.innerHeight * 1.08 })
})
await page.waitForTimeout(1800)
await page.screenshot({ path: path.join(outputDir, 'story.png') })

await page.evaluate(() => localStorage.setItem('storagepulse.token', 'demo-visual-qa'))
await page.evaluate(() => window.scrollTo({ top: 0 }))
await page.locator('a[href="/login"]').last().click()
await page.waitForURL('**/cockpit')
await page.waitForTimeout(2200)
await page.screenshot({ path: path.join(outputDir, 'cockpit.png') })

await browser.close()
if (browserErrors.length) {
  process.stderr.write(`${browserErrors.join('\n')}\n`)
  process.exitCode = 1
} else {
  process.stdout.write('Visual QA captured landing, story and cockpit with no page errors.\n')
}
