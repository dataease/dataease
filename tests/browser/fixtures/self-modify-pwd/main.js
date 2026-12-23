import { createApp } from 'vue'
import ElementPlus from 'element-plus-secondary'
import 'element-plus-secondary/dist/index.css'
import Login from 'login-component'
import { Icon } from '@/components/icon-custom'
createApp(Login)
  .use(ElementPlus, { namespace: 'ed' })
  .component('Icon', Icon)
  .directive('dompurify-html', {})
  .mount('#app')
