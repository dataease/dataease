const { test, expect } = module.require(process.env.PLAYWRIGHT_TEST_MODULE || '@playwright/test')
const profile = {
  id: '100',
  account: 'synthetic-user',
  name: 'Synthetic user',
  email: 'user@example.test',
  phone: '',
  phonePrefix: '+86',
  roleIds: ['101', '102'],
  roleNames: ['财务分析', '销售统计'],
  enable: true,
  mfaEnable: true
}
const profileUrl = '**/user/personInfo*'
const path = '/#/user-center/index?tab=1'
const edit = page => page.getByRole('button', { name: '编辑' }).click()

test.beforeEach(async ({ page }) => {
  await page.route('**/role/user/option', route => route.fulfill({ status: 403 }))
  await page.route(profileUrl, route => route.fulfill({ json: { data: profile } }))
})

test('profile and edit use only bound role names without posting them back', async ({ page }) => {
  const requests = []
  page.on('request', request => {
    const { pathname, search } = new URL(request.url())
    if (['/user/personInfo', '/role/user/option'].includes(pathname)) {
      requests.push(request.method() + ' ' + pathname + search)
    }
  })
  let saved
  await page.route('**/user/personEdit', async route => {
    saved = route.request().postDataJSON()
    await route.fulfill({ json: { code: 0 } })
  })
  await page.goto(path)
  await expect(page.locator('.role')).toHaveText(profile.roleNames)
  await expect(page.getByText('启用', { exact: true })).toBeVisible()
  await edit(page)
  const drawer = page.getByRole('dialog')
  for (const name of profile.roleNames) await expect(drawer.getByText(name)).toBeVisible()
  await drawer.getByLabel('姓名').fill('New name')
  await drawer.getByRole('button', { name: '保存' }).click()
  await expect(drawer).toBeHidden()
  expect(saved).toEqual({
    id: profile.id,
    name: 'New name',
    email: profile.email,
    phone: '',
    phonePrefix: '+86',
    mfaEnable: true
  })
  await expect
    .poll(() => requests)
    .toEqual(Array(3).fill('GET /user/personInfo?withRoleNames=true'))
  await page.evaluate(async () => (await import('/main.ts')).personInfoApi())
  expect(requests.at(-1)).toBe('GET /user/personInfo')
})

test('legacy profiles retain their status without role names', async ({ page }) => {
  const data = { ...profile, roleNames: undefined, enable: false }
  await page.route(profileUrl, route => route.fulfill({ json: { data } }))
  await page.goto(path)
  await expect(page.getByText(profile.account)).toBeVisible()
  await expect(page.getByText('失效')).toBeVisible()
  await expect(page.locator('.base-info-item').filter({ hasText: 'commons.role' })).toContainText(
    '-'
  )
  await edit(page)
  await expect(page.getByRole('dialog').getByText('-', { exact: true })).toBeVisible()
})

test('admin profile without an enable flag has no inferred status', async ({ page }) => {
  const data = { id: '1', account: 'admin', name: '管理员', mfaEnable: false }
  await page.route(profileUrl, route => route.fulfill({ json: { data } }))
  await page.goto('/?admin#/user-center/index?tab=1')
  await expect(page.getByText(data.name)).toBeVisible()
  await expect(page.locator('.base-info-item').filter({ hasText: 'user.state' })).toContainText('-')
  await edit(page)
  await expect(page.getByRole('dialog').getByLabel('姓名')).toHaveValue(data.name)
})

test('profile failures allow retry and never offer stale edits', async ({ page }) => {
  const errors = []
  page.on('pageerror', error => errors.push(error.message))
  const failOnce = () =>
    page.route(profileUrl, route => route.fulfill({ status: 500 }), { times: 1 })
  await failOnce()
  await page.goto(path)
  const retry = page.getByRole('button', { name: '刷新' })
  await expect(retry).toBeEnabled()
  await expect(page.getByText('失效')).toHaveCount(0)
  await retry.click()
  await expect(page.getByText(profile.account)).toBeVisible()
  await failOnce()
  const failed = page.waitForResponse(response => response.status() === 500)
  await edit(page)
  await failed
  await expect(page.getByRole('button', { name: '编辑' })).toBeEnabled()
  await expect(page.getByRole('dialog')).toBeHidden()
  await edit(page)
  await expect(page.getByRole('dialog').getByLabel('姓名')).toHaveValue(profile.name)
  expect(errors).toEqual([])
})

test('tab changes discard delayed edits without affecting a newer edit', async ({ page }) => {
  await page.goto(path)
  const button = page.getByRole('button', { name: '编辑' })
  await expect(button).toBeEnabled()
  const pending = []
  await page.route(profileUrl, route => {
    pending.push(route)
  })
  const respond = async name => {
    const finished = page.waitForEvent('requestfinished', req => req === pending[0].request())
    await pending[0].fulfill({ json: { data: { ...profile, name } } })
    await finished
    pending.shift()
    await page.evaluate(
      () => new Promise(resolve => requestAnimationFrame(() => requestAnimationFrame(resolve)))
    )
  }
  const tabs = page.locator('.user-tabs')
  const drawer = page.getByRole('dialog')
  await edit(page)
  await expect.poll(() => pending.length).toBe(1)
  await tabs.getByText('API Key').click()
  await respond('Late')
  await expect(drawer).toBeHidden()

  await tabs.getByText('commons.personal_info').click()
  await edit(page)
  await expect.poll(() => pending.length).toBe(1)
  await tabs.getByText('user.change_password').click()
  await tabs.getByText('commons.personal_info').click()
  await edit(page)
  await expect.poll(() => pending.length).toBe(2)
  await respond('Obsolete')
  await expect(drawer).toBeHidden()
  await expect(button).toBeDisabled()
  await respond('Current')
  await expect(drawer.getByLabel('姓名')).toHaveValue('Current')
})

test('long role names fit within the edit drawer', async ({ page }) => {
  const name = '分析'.repeat(32)
  await page.route(profileUrl, route =>
    route.fulfill({ json: { data: { ...profile, roleNames: [name] } } })
  )
  await page.goto(path)
  await edit(page)
  const drawer = page.getByRole('dialog')
  await expect(drawer.getByText(name)).toBeVisible()
  const widths = await drawer.locator('form').evaluate(form => [form.scrollWidth, form.clientWidth])
  expect(widths[0]).toBeLessThanOrEqual(widths[1])
})

const open = async page => {
  await page.goto(path)
  await edit(page)
  await page.getByRole('button', { name: '取消绑定', exact: true }).click()
  const dialog = page.getByRole('dialog').filter({ hasText: '确认取消绑定 MFA？' })
  await expect(dialog).toBeVisible()
  return { dialog, input: dialog.getByPlaceholder('请输入六位验证码') }
}
for (const code of ['', '123', '123456']) {
  test(`Enter with '${code}' preserves URL and dialog without unbinding`, async ({ page }) => {
    const requests = [],
      navigations = [],
      errors = []
    page.on('pageerror', error => errors.push(error.message))
    page.on('framenavigated', frame => {
      if (frame === page.mainFrame()) navigations.push(frame.url())
    })
    await page.route('**/user/mfaUnbind/*', async route => {
      requests.push(route.request().url())
      await route.fulfill({ json: { data: '0' } })
    })
    const { dialog, input } = await open(page)
    const url = page.url(),
      count = navigations.length
    await input.fill(code)
    await input.press('Enter')
    await page.waitForTimeout(300)
    expect(page.url()).toBe(url)
    expect(navigations).toHaveLength(count)
    await expect(dialog).toBeVisible()
    expect(requests).toHaveLength(0)
    expect(errors).toEqual([])
  })
}
test('click confirm still validates and completes unbinding', async ({ page }) => {
  const requests = []
  await page.route('**/user/mfaUnbind/*', async route => {
    requests.push(route.request().url())
    await route.fulfill({ json: { data: '0' } })
  })
  const { dialog, input } = await open(page)
  const confirm = dialog.getByRole('button', { name: '取消绑定', exact: true })
  await input.fill('123')
  await confirm.click()
  await expect(dialog.getByText('请输入六位验证码', { exact: true })).toBeVisible()
  expect(requests).toHaveLength(0)
  await input.fill('123456')
  await confirm.click()
  await expect(dialog).toBeHidden()
  expect(requests).toHaveLength(1)
  expect(requests[0]).toMatch(/\/user\/mfaUnbind\/123456$/)
  expect(new URL(page.url()).search).toBe('')
})
test('cancel and reopen remain usable after Enter', async ({ page }) => {
  const { dialog, input } = await open(page)
  await input.fill('123456')
  await input.press('Enter')
  await dialog.getByRole('button', { name: '取消', exact: true }).click()
  await expect(dialog).toBeHidden()
  await page.getByRole('button', { name: '取消绑定', exact: true }).click()
  await expect(page.getByPlaceholder('请输入六位验证码')).toHaveValue('')
})
