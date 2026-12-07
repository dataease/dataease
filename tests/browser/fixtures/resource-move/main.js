import { createApp, h, ref } from 'vue'
import ElementPlus from 'element-plus-secondary'
import 'element-plus-secondary/dist/index.css'
import ResourceMoveDialog from '@/views/common/ResourceMoveDialog.vue'
import { source, treeData } from './bridge.js'

createApp({
  setup() {
    const dialog = ref()
    const kind = new URLSearchParams(location.search).get('kind') || 'dashboard'
    return () => [
      h('button', { onClick: () => dialog.value.open(kind, source, treeData) }, '打开移动弹窗'),
      h(ResourceMoveDialog, { ref: dialog })
    ]
  }
}).use(ElementPlus, { namespace: 'ed' }).mount('#app')
