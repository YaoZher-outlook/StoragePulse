import { fileURLToPath } from 'node:url'
import path from 'node:path'
import { startVitest } from 'vitest/node'

const root = path.resolve(fileURLToPath(new URL('..', import.meta.url)))

// Programmatic configuration avoids bundling a config file and works in restricted CI sandboxes.
await startVitest('test', [], {
  root,
  config: false,
  run: true,
  environment: 'jsdom',
  globals: true,
  setupFiles: [path.join(root, 'src/test/setup.ts')],
}, {
  resolve: { alias: { '@': path.join(root, 'src') } },
})
