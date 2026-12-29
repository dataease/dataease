import { defineConfig } from 'vite'
import vue from '@vitejs/plugin-vue'
import { fileURLToPath } from 'node:url'
import { tmpdir } from 'node:os'
import path from 'node:path'
const root = fileURLToPath(new URL('.', import.meta.url))
const frontend = fileURLToPath(new URL('../..', import.meta.url))
const bridge = root + 'bridge.ts'
export default defineConfig({
  root,
  cacheDir: path.join(tmpdir(), 'dataease-mfa-unbind-vite-cache'),
  plugins: [vue()],
  resolve: {
    dedupe: ['vue'],
    alias: [
      ...[
        '@/hooks/web/useI18n',
        '@/store/modules/user',
        '@/config/axios',
        '@/hooks/web/useCache',
        '@/router',
        '@/store/modules/app',
        '@/utils/languageSwitch'
      ].map(find => ({ find, replacement: bridge })),
      ...[
        '../../component/login/MfaStep.vue',
        '@/views/menu/user-center/UpdatePwd.vue',
        '@/views/menu/user-center/ApiKey.vue',
        '@/views/menu/user-center/AccountBinding.vue'
      ].map(find => ({ find, replacement: root + 'MfaStepStub.vue' })),
      { find: '@', replacement: frontend + 'src' }
    ]
  },
  server: { host: '127.0.0.1', port: 7098, strictPort: true, fs: { allow: [root, frontend] } }
})
