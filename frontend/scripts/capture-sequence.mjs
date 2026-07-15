import { spawn } from 'node:child_process'
import { existsSync } from 'node:fs'
import { mkdir, readdir, rm, stat } from 'node:fs/promises'
import path from 'node:path'
import process from 'node:process'
import { fileURLToPath } from 'node:url'
import { chromium } from 'playwright-core'
import sharp from 'sharp'

const FRAME_COUNT = 48
const MAX_TOTAL_BYTES = 12 * 1024 * 1024
const currentDir = path.dirname(fileURLToPath(import.meta.url))
const projectRoot = path.resolve(currentDir, '..')
const outputDir = path.join(projectRoot, 'public', 'frames')
const externalBaseUrl = process.env.CAPTURE_BASE_URL
const baseUrl = externalBaseUrl ?? 'http://127.0.0.1:4173'

function browserExecutable() {
  const candidates = process.platform === 'win32'
    ? [
        'C:\\Program Files (x86)\\Microsoft\\Edge\\Application\\msedge.exe',
        'C:\\Program Files\\Microsoft\\Edge\\Application\\msedge.exe',
        'C:\\Program Files\\Google\\Chrome\\Application\\chrome.exe',
      ]
    : ['/usr/bin/microsoft-edge', '/usr/bin/google-chrome', '/usr/bin/chromium']
  const executable = candidates.find(existsSync)
  if (!executable) throw new Error('No supported Edge/Chrome executable was found.')
  return executable
}

async function waitForServer(url, timeoutMs = 30_000) {
  const deadline = Date.now() + timeoutMs
  while (Date.now() < deadline) {
    try {
      const response = await fetch(url)
      if (response.ok) return
    } catch { /* server is still starting */ }
    await new Promise((resolve) => setTimeout(resolve, 300))
  }
  throw new Error(`Preview server did not become ready at ${url}. Run pnpm build first.`)
}

let server
let browser
try {
  if (!externalBaseUrl) {
    const viteCli = path.join(projectRoot, 'node_modules', 'vite', 'bin', 'vite.js')
    server = spawn(process.execPath, [viteCli, 'preview', '--host', '127.0.0.1', '--port', '4173', '--configLoader', 'runner'], {
      cwd: projectRoot,
      stdio: ['ignore', 'pipe', 'pipe'],
      windowsHide: true,
    })
    server.stderr.on('data', (chunk) => process.stderr.write(chunk))
  }

  await waitForServer(baseUrl)
  await mkdir(outputDir, { recursive: true })
  for (const name of await readdir(outputDir)) {
    if (/^\d{4}\.webp$/.test(name)) await rm(path.join(outputDir, name))
  }

  browser = await chromium.launch({
    executablePath: browserExecutable(),
    headless: true,
    args: ['--disable-gpu', '--no-first-run', '--hide-scrollbars'],
  })
  const page = await browser.newPage({ viewport: { width: 1600, height: 900 }, deviceScaleFactor: 1 })
  page.on('console', (message) => {
    if (message.type() === 'error') process.stderr.write(`[browser] ${message.text()}\n`)
  })

  for (let frame = 1; frame <= FRAME_COUNT; frame += 1) {
    await page.goto(`${baseUrl}/capture?capture=1&frame=${frame}`, { waitUntil: 'networkidle' })
    await page.waitForFunction(
      (expected) => window.__STORAGEPULSE_CAPTURE_READY__ === expected,
      frame,
      { timeout: 8_000 },
    )
    const screenshot = await page.screenshot({ type: 'png' })
    const fileName = `${String(frame).padStart(4, '0')}.webp`
    await sharp(screenshot)
      .resize(1600, 900, { fit: 'cover' })
      .webp({ quality: 75, effort: 4 })
      .toFile(path.join(outputDir, fileName))
    process.stdout.write(`\rCaptured ${String(frame).padStart(2, '0')} / ${FRAME_COUNT}`)
  }

  const frameFiles = (await readdir(outputDir)).filter((name) => /^\d{4}\.webp$/.test(name))
  const totalBytes = (await Promise.all(frameFiles.map((name) => stat(path.join(outputDir, name))))).reduce((sum, item) => sum + item.size, 0)
  process.stdout.write(`\n${frameFiles.length} frames · ${(totalBytes / 1024 / 1024).toFixed(2)} MB\n`)
  if (frameFiles.length !== FRAME_COUNT) throw new Error(`Expected ${FRAME_COUNT} frames, got ${frameFiles.length}.`)
  if (totalBytes > MAX_TOTAL_BYTES) throw new Error(`Frame sequence exceeds the 12 MB budget: ${(totalBytes / 1024 / 1024).toFixed(2)} MB.`)
} finally {
  await browser?.close()
  server?.kill()
}
