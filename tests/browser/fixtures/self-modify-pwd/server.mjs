import { createRequire } from 'node:module'
import { fileURLToPath } from 'node:url'
import path from 'node:path'
const root = fileURLToPath(new URL('.', import.meta.url))
const frontend = path.resolve(root, '../../../../core/core-frontend')
const require = createRequire(path.join(frontend, 'package.json'))
const { createServer } = await import(require.resolve('vite'))
const { default: svg } = await import(require.resolve('vite-svg-loader'))
const { default: vue } = await import(require.resolve('@vitejs/plugin-vue'))
const bridge = path.join(root, 'bridge.js')
const server = await createServer({
  cacheDir: path.join(root, 'node_modules/.vite'),
  configFile: false,
  root,
  plugins: [vue(), svg({ svgo: false })],
  resolve: {
    alias: [
      ...[
        '@/api/login',
        '@/api/sensitive',
        '@/hooks/web/useI18n',
        '@/hooks/web/useCache',
        '@/store/modules/app',
        '@/store/modules/appearance',
        '@/store/modules/user',
        '@/router',
        '@/utils/logout',
        '@/utils/utils',
        '@/utils/encryption',
      ].map((find) => ({ find, replacement: bridge })),
      {
        find: '@/views/component/login/Handler.vue',
        replacement: path.join(root, 'handler.js'),
      },
      {
        find: '@/views/component/login/InvalidPwd.vue',
        replacement: path.join(root, 'invalid.js'),
      },
      {
        find: 'element-resize-detector',
        replacement: path.join(root, 'resize.js'),
      },
      {
        find: 'login-component',
        replacement: path.join(frontend, 'src/views/login/index.vue'),
      },
      { find: '@', replacement: path.join(frontend, 'src') },
      {
        find: 'vue',
        replacement: path.join(
          frontend,
          'node_modules/vue/dist/vue.esm-bundler.js'
        ),
      },
      {
        find: 'element-plus-secondary',
        replacement: path.join(frontend, 'node_modules/element-plus-secondary'),
      },
    ],
  },
  server: {
    host: '127.0.0.1',
    port: 4199,
    strictPort: true,
    fs: { allow: [root, frontend] },
  },
})
await server.listen()
for (const signal of ['SIGINT', 'SIGTERM'])
  process.on(signal, async () => {
    await server.close()
    process.exit()
  })
