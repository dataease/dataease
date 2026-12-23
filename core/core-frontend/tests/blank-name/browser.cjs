/* eslint-disable @typescript-eslint/no-var-requires */
const { test, expect } = require(process.env.PLAYWRIGHT_TEST_MODULE || '@playwright/test')
const fs = require('node:fs/promises')
const path = require('node:path')
const os = require('node:os')
const { pathToFileURL } = require('node:url')
const cases = require('./cases.json')
const frontend = path.resolve(__dirname, '../..')
let server, dir

test.beforeAll(async () => {
  dir = await fs.realpath(await fs.mkdtemp(path.join(os.tmpdir(), 'blank-name-')))
  await fs.writeFile(
    path.join(dir, 'index.html'),
    '<div id="app"></div><script type="module" src="/main.ts"></script>'
  )
  await fs.writeFile(
    path.join(dir, 'bridge.ts'),
    `
import zh from '${frontend}/src/locales/zh-CN';
export default {post:async()=>({data:[]})};
export const t=key=>key.split('.').reduce((value,part)=>value?.[part],zh)||key;
export const useI18n=()=>({t});export const useUserStoreWithOut=()=>({getUid:'1',setUser:()=>undefined});
export { EMAIL_REGEX, isBlankName } from '${frontend}/src/utils/validate';
export const useClipboard=()=>({toClipboard:async()=>undefined});
export const Icon={render:()=>null};
export const sysOrgMemberCandidatesApi=async()=>({data:[]});
const variable={id:'unit',name:'单位代码',type:'text'};
const options=Array.from({length:2005},(_,i)=>({id:'value-'+i,value:'UNIT-'+String(i).padStart(4,'0'),valueDesc:i===2004?'特殊研发单位':'普通单位'}));
export const searchVariableApi=async()=>({data:[variable]});
export const valueForVariable=async()=>{window.valueRequests=(window.valueRequests||0)+1;return {data:options}};
export const queryFormApi=async()=>({data:{id:'synthetic-user',account:'sample',name:'示例用户',email:'sample@example.invalid',enable:true,mfaEnable:false,roleIds:[],defaultOid:null,variables:[{variableId:'unit',variableType:'text',sysVariableDto:variable,variableValueIds:['value-7'],valueList:[]}]}});
export const searchApi=async()=>({data:[]});export const roleOptionForUserApi=async()=>({data:[]});export const defaultPwdApi=async()=>({data:'synthetic-only'});
export const roleDetailApi=async()=>({data:{id:'role',name:'原角色',typeCode:0}});
export const personInfoApi=queryFormApi;
export const userCreateApi=async data=>{window.saved=JSON.parse(JSON.stringify(data));return {}};export const userEditApi=userCreateApi;export const personEditApi=userCreateApi;export const roleCreateApi=userCreateApi;export const roleEditApi=userCreateApi;export const saveApi=userCreateApi;export const updateApi=userCreateApi;
`
  )
  await fs.writeFile(
    path.join(dir, 'main.ts'),
    `
import {createApp,h,ref} from 'vue';import ElementPlus from 'element-plus-secondary';import 'element-plus-secondary/dist/index.css';
import UserForm from '${frontend}/src/views/menu/system/sysuser/UserForm.vue';
import OrgForm from '${frontend}/src/views/menu/system/org/DeptEditor.vue';
import RoleForm from '${frontend}/src/views/menu/system/member/RoleForm.vue';
import PersonForm from '${frontend}/src/views/menu/user-center/UserForm.vue';import {t} from './bridge';
const app=createApp({setup(){const org=ref(),role=ref(),user=ref(),person=ref();return()=>h('main',[
h('button',{onClick:()=>org.value.createOrg()},'org-add'),h('button',{onClick:()=>org.value.editOrg({id:'org',name:'原组织'})},'org-edit'),
h('button',{onClick:()=>role.value.init()},'role-add'),h('button',{onClick:()=>role.value.edit('role')},'role-edit'),
h('button',{onClick:()=>user.value.init()},'user-add'),h('button',{onClick:()=>user.value.edit('synthetic-user')},'user-edit'),
h('button',{onClick:()=>person.value.edit()},'person-edit'),
h(OrgForm,{ref:org}),h(RoleForm,{ref:role}),h(UserForm,{ref:user}),h(PersonForm,{ref:person})])}});
app.config.globalProperties.$t=t;app.use(ElementPlus,{namespace:'ed'});app.mount('#app');
`
  )
  const { createServer } = await import(
    pathToFileURL(require.resolve('vite', { paths: [frontend] }))
  )
  const { default: vue } = await import(
    pathToFileURL(require.resolve('@vitejs/plugin-vue', { paths: [frontend] }))
  )
  const bridge = path.join(dir, 'bridge.ts')
  server = await createServer({
    configFile: false,
    optimizeDeps: {
      noDiscovery: true,
      include: ['vue', 'element-plus-secondary']
    },
    root: dir,
    cacheDir: path.join(dir, 'cache'),
    resolve: {
      alias: [
        ...[
          '@/hooks/web/useI18n',
          '@/store/modules/user',
          '@/utils/validate',
          '@/api/user',
          '@/api/variable',
          '@/api/org',
          '@/config/axios',
          '@/views/menu/system/org/api',
          '@/components/icon-custom'
        ].map(find => ({ find, replacement: bridge })),
        { find: 'vue-clipboard3', replacement: path.join(dir, 'clipboard.ts') },
        { find: '@', replacement: path.join(frontend, 'src') },
        {
          find: /^vue$/,
          replacement: require.resolve('vue/dist/vue.runtime.esm-bundler.js', { paths: [frontend] })
        },
        {
          find: /^element-plus-secondary$/,
          replacement: path.join(frontend, 'node_modules/element-plus-secondary/es/index.mjs')
        },
        {
          find: 'element-plus-secondary/',
          replacement: path.join(frontend, 'node_modules/element-plus-secondary/')
        }
      ],
      dedupe: ['vue']
    },
    plugins: [
      vue(),
      {
        name: 'fixture-svg',
        enforce: 'pre',
        resolveId(id) {
          if (id === './api' || id === '@/config/axios') return bridge
          if (id.endsWith('/MfaStep.vue')) return '\0fixture-svg'
          if (id.endsWith('.svg')) return '\0fixture-svg'
        },
        load(id) {
          if (id === '\0fixture-svg') return 'export default {render(){return null}}'
        }
      }
    ],
    server: { host: '127.0.0.1', port: 7117, strictPort: true, fs: { allow: [dir, frontend] } }
  })
  await fs.writeFile(
    path.join(dir, 'clipboard.ts'),
    "export {useClipboard as default} from './bridge'"
  )
  await server.listen()
})
test.afterAll(async () => {
  await server?.close()
  if (dir) await fs.rm(dir, { recursive: true, force: true })
})

for (const mode of [
  'org-add',
  'org-edit',
  'role-add',
  'role-edit',
  'user-add',
  'user-edit',
  'person-edit'
]) {
  test(`${mode} rejects blank names and preserves visible names`, async ({ page }) => {
    const errors = []
    page.on('pageerror', error => errors.push(error.message))
    await page.goto('http://127.0.0.1:7117')
    await page.getByRole('button', { name: mode, exact: true }).click()
    const form = page.locator('.ed-form:visible')
    const items = form.locator('.ed-form-item')
    const nameItem = mode.startsWith('user-') ? items.nth(1) : items.first()
    const input = nameItem.locator('input').first()
    const save = page
      .getByRole('button', { name: mode === 'person-edit' ? '保存' : '确定', exact: true })
      .last()
    if (mode === 'user-add') {
      await items.nth(0).locator('input').fill('synthetic_sample')
      await items.nth(2).locator('input').fill('sample@example.invalid')
    }
    for (const name of cases.uiBlank) {
      await input.fill(name)
      await input.press('Tab')
      await expect(nameItem.locator('.ed-form-item__error')).toBeVisible()
    }
    await save.click()
    expect(await page.evaluate(() => window.saved)).toBeUndefined()
    await input.fill('研发 二部')
    await input.press('Tab')
    await expect(nameItem.locator('.ed-form-item__error')).toBeHidden()
    await save.click()
    await expect.poll(() => page.evaluate(() => window.saved?.name)).toBe('研发 二部')
    expect(errors).toEqual([])
  })
}

test('shared classifier rejects control characters and preserves visible emoji', async ({
  page
}) => {
  await page.goto('http://127.0.0.1:7117')
  const result = await page.evaluate(
    async ({ sourcePath, blank, visible }) => {
      const { isBlankName } = await import('/@fs' + sourcePath)
      return {
        blank: [...blank, undefined].every(isBlankName),
        visible: visible.every(value => !isBlankName(value))
      }
    },
    { sourcePath: path.join(frontend, 'src/utils/validate.ts'), ...cases }
  )
  expect(result).toEqual({ blank: true, visible: true })
})
