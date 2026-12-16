/* eslint-disable @typescript-eslint/no-var-requires -- CommonJS test entry */
const { test, expect } = require('../../../../tests/browser/node_modules/@playwright/test')
const { build } = require('esbuild')
const { resolve } = require('node:path')
const src = resolve(__dirname, '../../src')

// Run the real entry points, Pinia stores and browser cache. Capture the session before locale requests.
for (const entry of ['index', 'mobile', 'panel']) {
  test(entry + ' expires only legacy proxy logins before startup requests', async ({ page }) => {
    const bundle = await build({
      stdin: {
        resolveDir: src,
        contents: `
          import {useCache} from './hooks/web/useCache'
          const {wsCache} = useCache()
          window.start = async proxy => {
            wsCache.set('user.token', 'fixture')
            wsCache.set('user.oid', 'org')
            wsCache.set('user.proxyInfo', proxy)
            wsCache.set('unrelated', 'keep')
            window.snapshot = () => ['user.token','user.oid','user.proxyInfo','unrelated'].map(k=>wsCache.get(k) ?? null)
            await import('./pages/${entry}/main')
            if (window.DataEaseBi) {
              const panel = new window.DataEaseBi('DashboardPanel',{token:'embedded',baseUrl:location.origin+'/'})
              await panel.initialize({container:'#app'})
              panel.destroy()
            }
            return window.beforeRequests
          }`
      },
      alias: { '@': src },
      bundle: true,
      write: false,
      define: { 'import.meta.env.VITE_VERSION': '"test"' },
      plugins: [
        {
          name: 'ui',
          setup(b) {
            b.onResolve(
              {
                filter:
                  /^(\.\/App\.vue|normalize\.css|\.\.\/\.\.\/websocket|\.\/locale$|@\/(style|plugins|permission|router|custom-component|directive|api|utils|store\/modules\/(app|appearance)|hooks\/web\/useLocale))/
              },
              () => ({ path: 'ui', namespace: 'mock' })
            )
            b.onLoad({ filter: /.*/, namespace: 'mock' }, () => ({
              contents: `
          export default {render(){return null},install(){}}
          export const setupI18n=()=>{window.beforeRequests=window.snapshot()}
          export const setupRouter=()=>{},setupCustomComponent=()=>{},setupElementPlus=()=>{},installDirective=()=>{},getDefaultSettings=()=>({}),ensureDekey=()=>{}
          export const useAppStoreWithOut=()=>({setIsDataEaseBi(){},setXpackValid(){}}),useAppearanceStoreWithOut=()=>({setAppearance(){}})
          export const clearConfigRequestCaches=()=>{},clearBindings=()=>{},clearResourceImages=()=>{},useLocaleStoreWithOut=()=>({getLocaleMap:[],getCurrentLocale:{lang:'zh-CN'},setLang(){}})
          export const useLocale=()=>({changeLocale:async l=>l}),getBrowserLanguages=()=>[],resolveLocale=()=>'zh-CN',requireSwitchLanguage=async l=>l,userInfo=async()=>({data:{id:'embed',oid:'embedded-org'}})
        `
            }))
          }
        }
      ]
    })
    await page.route('**/*', route =>
      route.fulfill({ contentType: 'text/html', body: '<div id="app"></div>' })
    )
    for (const size of [128, 256, 0, null]) {
      const proxy =
        size === null
          ? null
          : {
              proxy: true,
              proxySecret: size ? Buffer.alloc(size).toString('base64') : 'v2.fixture'
            }
      await page.goto('https://bi.test/app/' + (entry === 'mobile' ? 'mobile.html' : ''))
      await page.addScriptTag({ content: bundle.outputFiles[0].text })
      expect(await page.evaluate(p => window.start(p), proxy)).toEqual(
        size ? [null, null, null, 'keep'] : ['fixture', 'org', proxy, 'keep']
      )
    }
  })
}
