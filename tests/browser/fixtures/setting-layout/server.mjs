import { createRequire } from 'node:module'
import { fileURLToPath } from 'node:url'
import path from 'node:path'

const root = fileURLToPath(new URL('.', import.meta.url))
const frontend = path.resolve(root, '../../../../core/core-frontend')
const port = Number(process.env.SETTING_LAYOUT_TEST_PORT || '4213')
const require = createRequire(path.join(frontend, 'package.json'))
const { createServer } = await import(require.resolve('vite'))
const { default: vue } = await import(require.resolve('@vitejs/plugin-vue'))

const server = await createServer({
  configFile: false,
  root: frontend,
  plugins: [
    vue(),
    {
      name: 'setting-layout-fixture',
      configureServer(server) {
        server.middlewares.use((request, response, next) => {
          if (request.url?.split('?')[0] !== '/') return next()
          response.setHeader('Content-Type', 'text/html')
          response.end(
            `<div id="app"></div><script type="module" src="/@fs/${path.join(root, 'main.js')}"></script>`
          )
        })
      }
    }
  ],
  optimizeDeps: { entries: [path.join(root, 'main.js')] },
  cacheDir: path.join(root, '../../output/setting-layout-vite-cache'),
  resolve: {
    alias: [
      { find: '@', replacement: path.join(frontend, 'src') },
      { find: 'vue', replacement: path.join(frontend, 'node_modules/vue/dist/vue.esm-bundler.js') },
      {
        find: 'element-plus-secondary',
        replacement: path.join(frontend, 'node_modules/element-plus-secondary')
      }
    ]
  },
  server: { host: '127.0.0.1', port, strictPort: true, fs: { allow: [root, frontend] } }
})

await server.listen()
for (const signal of ['SIGINT', 'SIGTERM']) {
  process.on(signal, async () => {
    await server.close()
    process.exit()
  })
}
