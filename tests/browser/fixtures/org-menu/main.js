import { createApp, h } from 'vue'
import ElementPlus, { ElConfigProvider } from 'element-plus-secondary'
import 'element-plus-secondary/dist/index.css'
import OrgManagement from '@/views/pages/menu/system/org/index.vue'

const style = document.createElement('style')
style.textContent = `
  * { box-sizing: border-box; margin: 0; padding: 0 }
  body { font-family: sans-serif; font-size: 14px }
  #app { height: 500px; padding: 16px }
`
document.head.appendChild(style)

createApp({
  render: () => h(ElConfigProvider, { namespace: 'ed' }, () => h(OrgManagement))
})
  .use(ElementPlus)
  .mount('#app')
