import assert from 'node:assert/strict'
import fs from 'node:fs'
import vm from 'node:vm'
import { test } from 'node:test'
import ts from 'typescript'
import { createRouter, createMemoryHistory } from 'vue-router_2'

function script(path) {
  const source = ts.createSourceFile(path, fs.readFileSync(path, 'utf8'), ts.ScriptTarget.Latest)
  const code = source.statements
    .filter(node => !ts.isImportDeclaration(node))
    .map(node => node.getText(source))
    .join('\n')
  return ts.transpileModule(code, {
    compilerOptions: { target: ts.ScriptTarget.ES2020, module: ts.ModuleKind.CommonJS }
  }).outputText
}

const redirect = {}
vm.runInNewContext(script('src/utils/loginRedirect.ts'), { exports: redirect })
const guard = script('src/permission.ts')
const noop = () => undefined

function setup({ iframe = false, div = false, opener = null, name = '', search = '' } = {}) {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: ['/dashboard', '/dvCanvas', '/preview', '/login', '/404'].map(path => ({
      path,
      component: {}
    }))
  })
  const session = { loggedIn: false, allowed: true, menusLoaded: false }
  const permissionStore = {
    get getIsAddRouters() {
      return session.menusLoaded
    },
    setIsAddRouters: loaded => (session.menusLoaded = loaded),
    getAddRouters: [],
    setCurrentPath: noop,
    generateRoutes: noop
  }
  vm.runInNewContext(guard, {
    router,
    loginPath: redirect.loginPath,
    URLSearchParams,
    window: { opener, name, location: { search } },
    usePermissionStoreWithOut: () => permissionStore,
    interactiveStoreWithOut: () => ({ initInteractive: noop }),
    useUserStoreWithOut: () => ({ getUid: true }),
    useAppStoreWithOut: () => ({ getIsDataEaseBi: div, setXpackValid: noop }),
    useAppearanceStoreWithOut: () => ({ setAppearance: noop, setFontList: noop }),
    useCache: () => ({
      wsCache: { get: key => key === 'user.token' && session.loggedIn, set: noop }
    }),
    useNProgress: () => ({ start: noop, done: noop }),
    usePageLoading: () => ({ loadStart: noop, loadDone: noop }),
    useLoading: () => ({ open: noop }),
    useEmbedded: () => ({}),
    getCachedDefaultSettings: () => ({}),
    getRoleRouters: () => [],
    isInIframe: () => iframe,
    isMobile: () => false,
    checkPlatform: () => false,
    pathValid: path => session.allowed || path === '/404',
    getFirstAuthMenu: () => null
  })
  return { session, router }
}

for (const path of ['/dashboard', '/dvCanvas']) {
  test(
    path + ' keeps the original editor and query across login and menu registration',
    async () => {
      const { session, router } = setup()
      const target = path + '?resourceId=982345678912345678&tab=A%26B&tab=C%2BD#section'
      await router.push(target)
      const login = router.currentRoute.value
      assert.equal(login.path, '/login')
      assert.equal(login.query.redirect, target)
      assert.equal(redirect.loginReturnPath(login), target)
      session.loggedIn = true
      await router.push(redirect.loginReturnPath(login))
      assert.equal(session.menusLoaded, true)
      assert.equal(router.currentRoute.value.fullPath, target)
      assert.deepEqual(router.currentRoute.value.query.tab, ['A&B', 'C+D'])
    }
  )
}

test('both fresh and existing menus enforce authorization after login', async () => {
  for (const menusLoaded of [false, true]) {
    const { session, router } = setup()
    Object.assign(session, { loggedIn: true, allowed: false, menusLoaded })
    await router.push('/dashboard?resourceId=7')
    assert.equal(router.currentRoute.value.path, '/404')
  }
})

test('embedded editors and previews preserve their existing entry points', async () => {
  for (const options of [
    { iframe: true },
    { div: true },
    { opener: {}, name: 'de-new-resource-window' },
    { opener: {}, search: '?de-embedded-window-args=fixture' }
  ]) {
    const { router } = setup(options)
    await router.push('/dashboard?resourceId=7')
    assert.equal(router.currentRoute.value.path, '/dashboard')
  }
  const { router } = setup({ opener: {} })
  await router.push('/dashboard?resourceId=7')
  assert.equal(router.currentRoute.value.path, '/login')
  await router.push('/preview?resourceId=7')
  assert.equal(router.currentRoute.value.path, '/preview')
})

test('existing login links preserve nested query and fragment and accept only local destinations', () => {
  const { router } = setup()
  const target = '/dashboard?resourceId=7&label=A%26B#section'
  assert.equal(redirect.loginReturnPath(router.resolve('/login?redirect=' + target)), target)
  for (const value of ['', '//external.invalid', 'https://external.invalid']) {
    const login = router.resolve(redirect.loginPath(value))
    assert.equal(redirect.loginReturnPath(login), '/workbranch/index')
  }
})
