import { createApp, h, ref } from 'vue'
import ElementPlus, { ElAside, ElConfigProvider, ElInput } from 'element-plus-secondary'
import 'element-plus-secondary/dist/index.css'
import SettingSplitLayout from '@/views/system/common/SettingSplitLayout.vue'
import SettingCardStack from '@/views/system/common/SettingCardStack.vue'
import SettingPageHeader from '@/views/system/common/SettingPageHeader.vue'
import SettingTableToolbar from '@/views/system/common/SettingTableToolbar.vue'

const style = document.createElement('style')
style.textContent = `
  * { box-sizing: border-box; margin: 0; padding: 0 }
  #app { width: 900px; }
  .split { height: 100px; }
  .split main { flex: 1; }
  .card { height: 90px; }
`
document.head.appendChild(style)

createApp({
  setup() {
    const count = ref(0)
    const keyword = ref('')
    const split = (id, sidebarWidth) =>
      h(SettingSplitLayout, { id, class: 'split', sidebarWidth }, {
        sidebar: () =>
          sidebarWidth
            ? h(ElAside, { class: 'setting-split-sidebar' }, () => 'Sidebar')
            : h('aside', { class: 'setting-split-sidebar' }, 'Sidebar'),
        default: () => h('main', 'Content')
      })
    return () =>
      h(ElConfigProvider, { namespace: 'ed' }, () => [
        split('default-split'),
        split('map-split', '200px'),
        h(SettingPageHeader, null, {
          title: () => h('h1', 'Title'),
          actions: () => h('button', { onClick: () => count.value++ }, `Clicked ${count.value}`)
        }),
        h(SettingCardStack, { style: { height: '120px' } }, () => [
          h('div', { class: 'setting-stack-item card' }, 'First'),
          h('div', { class: 'setting-stack-item card' }, 'Second')
        ]),
        h(SettingTableToolbar, null, {
          actions: () => h('button', { onClick: () => count.value++ }, 'Add'),
          filters: () =>
            h(ElInput, {
              modelValue: keyword.value,
              'onUpdate:modelValue': value => (keyword.value = value),
              placeholder: 'Search'
            })
        })
      ])
  }
})
  .use(ElementPlus)
  .mount('#app')
