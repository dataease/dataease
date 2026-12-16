import { createApp } from 'vue'
import '@/style/index.less'
import 'normalize.css/normalize.css'
import App from './App.vue'
import { setupI18n } from '@/plugins/vue-i18n'
import { setupStore } from '@/store'
import { useUserStoreWithOut } from '@/store/modules/user'
import { setupRouter } from '@/router/mobile'
import { setupElementPlus } from '@/plugins/element-plus'
// 注册数据大屏组件
import { setupCustomComponent } from '@/custom-component'
import { installDirective } from '@/directive'
import '@/permissionMobile'
const setupAll = async () => {
  const app = createApp(App)
  installDirective(app)
  useUserStoreWithOut().resetLegacyProxySession()
  await setupI18n(app)
  setupStore(app)
  setupRouter(app)
  setupElementPlus(app)
  setupCustomComponent(app)
  app.mount('#app')
}

setupAll()
