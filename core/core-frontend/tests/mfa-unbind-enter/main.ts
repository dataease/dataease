import { createApp } from 'vue'
import ElementPlus from 'element-plus-secondary'
import 'element-plus-secondary/dist/index.css'
import UserCenter from '../../src/views/pages/menu/user-center/index.vue'
export { personInfoApi } from '../../src/api/user'

createApp(UserCenter).use(ElementPlus).mount('#app')
