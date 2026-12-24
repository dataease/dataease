import { test, expect } from '@playwright/test'
const expired = {
  uid: '101',
  validityPeriod: 0,
  invalid: false,
  selfModifyAllowed: true,
  selfModifyChallenge: 'synthetic-password-reset-challenge',
  selfModifyExpiresAt: Date.now() + 300_000,
}
test.beforeEach(async ({ page }) => {
  await page.route('**/login/selfModifyPwd/cancel', (route) =>
    route.fulfill({ json: { code: 0 } })
  )
  await page.route('**/login/selfModifyPwd/verify', (route) =>
    route.fulfill({
      json: {
        code: 0,
        data: {
          credential: 'synthetic-reset-grant',
          expiresAt: Date.now() + 120_000,
        },
      },
    })
  )
})
async function login(page, data, query = '') {
  await page.route('**/fixture-login', (route) =>
    route.fulfill({ json: { data } })
  )
  await page.goto('/' + query)
  await page
    .getByPlaceholder(query.includes('ldap') ? '账号' : '账号/邮箱', {
      exact: true,
    })
    .fill('synthetic')
  await page.getByPlaceholder('密码', { exact: true }).fill('synthetic')
  await page.getByRole('button', { name: '登录', exact: true }).click()
}
test('eligible local login replaces the card, preserves branding and supports returning', async ({
  page,
}) => {
  await login(page, { invalidPwd: expired })
  await expect(
    page.getByRole('heading', { name: 'MFA 多因子认证' })
  ).toBeVisible()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeHidden()
  await expect(page.getByText('人人可用的开源 BI 工具')).toBeVisible()
  await expect(page.getByText('设置新密码', { exact: true })).toBeVisible()
  expect(await page.locator('form form').count()).toBe(0)
  expect(await page.evaluate(() => window.loginEvents)).toMatchObject({
    tokens: [],
    routes: [],
    invalid: 0,
    mfa: 0,
  })
  const box = await page.locator('.self-modify-pwd-card').boundingBox()
  expect(box.width).toBe(480)
  await page.getByPlaceholder('6 位验证码').fill('123456')
  await page.getByText('无法使用验证器？').click()
  await expect(
    page.getByRole('heading', { name: '无法完成身份验证' })
  ).toBeVisible()
  await expect(
    page.getByText('未通过已绑定验证器的验证，不能继续。')
  ).toBeVisible()
  await expect(
    page.getByText('请联系管理员核验身份并恢复验证方式。')
  ).toBeVisible()
  await expect(page.getByPlaceholder('6 位验证码')).toHaveCount(0)
  await expect(page.getByText('设置新密码', { exact: true })).toHaveCount(0)
  await page.screenshot({ path: 'output/self-modify-pwd-unavailable.png' })
  await page.getByRole('button', { name: '返回', exact: true }).click()
  await expect(
    page.getByRole('heading', { name: 'MFA 多因子认证' })
  ).toBeVisible()
  await expect(page.getByPlaceholder('6 位验证码')).toHaveValue('')
  await page.screenshot({ path: 'output/self-modify-pwd.png' })
  await page.getByText('无法使用验证器？').click()
  await page.getByRole('button', { name: '返回登录', exact: true }).click()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeVisible()
  await expect(page.getByPlaceholder('密码', { exact: true })).toHaveValue('')
})
for (const [name, invalidPwd] of [
  ['disabled or ineligible', { ...expired, selfModifyAllowed: false }],
  ['older server', { uid: '101', validityPeriod: 0, invalid: false }],
  ['initial password', { ...expired, invalid: true }],
  ['not expired', { ...expired, validityPeriod: 3 }],
])
  test(name + ' retains the existing password handler', async ({ page }) => {
    await login(page, { invalidPwd })
    await expect
      .poll(() => page.evaluate(() => window.loginEvents.invalid))
      .toBe(1)
    await expect(
      page.getByRole('heading', { name: 'MFA 多因子认证' })
    ).toHaveCount(0)
  })
test('LDAP never enters self-service even when metadata is present', async ({
  page,
}) => {
  await login(
    page,
    { invalidPwd: expired, token: 'synthetic-token', exp: 1 },
    '?category=ldap'
  )
  await expect
    .poll(() => page.evaluate(() => window.loginEvents.routes.length))
    .toBe(1)
  await expect(
    page.getByRole('heading', { name: 'MFA 多因子认证' })
  ).toHaveCount(0)
})

async function verifyIdentity(page) {
  await login(page, {
    invalidPwd: { ...expired, selfModifyExpiresAt: Date.now() + 300_000 },
  })
  await page.getByPlaceholder('6 位验证码').fill('123456')
  await page.getByRole('button', { name: '验证并继续' }).click()
  await expect(
    page.getByPlaceholder('请输入新密码', { exact: true })
  ).toBeVisible()
}
test('MFA grants only password change; save returns to login without a token', async ({
  page,
}) => {
  let saves = []
  await page.route('**/login/selfModifyPwd/save', async (route) => {
    saves.push(route.request().postDataJSON())
    await route.fulfill({ json: { code: 0 } })
  })
  await verifyIdentity(page)
  await page.getByPlaceholder('请输入新密码', { exact: true }).fill('NewPass2!')
  await page
    .getByPlaceholder('请输入确认密码', { exact: true })
    .fill('NewPass2!')
  await page.getByRole('button', { name: '保存新密码', exact: true }).click()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeVisible()
  await expect(page.getByPlaceholder('密码', { exact: true })).toHaveValue('')
  expect(saves).toEqual([
    {
      credential: 'synthetic-reset-grant',
      newPwd: 'NewPass2!',
      confirmPwd: 'NewPass2!',
    },
  ])
  expect(await page.evaluate(() => window.loginEvents.tokens)).toEqual([])
  expect(await page.evaluate(() => window.loginEvents.routes)).toEqual([])
})
for (const length of [20, 21, 35]) {
  test(`self-service password accepts all ${length} characters`, async ({ page }) => {
    const saves = []
    await page.route('**/login/selfModifyPwd/save', async (route) => {
      saves.push(route.request().postDataJSON())
      await route.fulfill({ json: { code: 0 } })
    })
    await verifyIdentity(page)
    const password = 'Aa1!' + 'x'.repeat(length - 4)
    const newPwd = page.getByPlaceholder('请输入新密码', { exact: true })
    const confirmPwd = page.getByPlaceholder('请输入确认密码', { exact: true })
    await newPwd.pressSequentially(password)
    await confirmPwd.pressSequentially(password)
    await expect(newPwd).toHaveValue(password)
    await expect(confirmPwd).toHaveValue(password)
    await page.getByRole('button', { name: '保存新密码', exact: true }).click()
    await expect(page.getByPlaceholder('账号/邮箱')).toBeVisible()
    expect(saves).toEqual([
      { credential: 'synthetic-reset-grant', newPwd: password, confirmPwd: password },
    ])
  })
}

test('self-service password inputs stop at 35 characters', async ({ page }) => {
  await verifyIdentity(page)
  const password = 'Aa1!' + 'x'.repeat(32)
  for (const placeholder of ['请输入新密码', '请输入确认密码']) {
    const input = page.getByPlaceholder(placeholder, { exact: true })
    await expect(input).toHaveAttribute('maxlength', '35')
    await input.pressSequentially(password)
    await expect(input).toHaveValue(password.slice(0, 35))
  }
})

test('confirmation mismatch cannot save; closing revokes the grant', async ({
  page,
}) => {
  const cancelled = []
  let saves = 0
  await page.route('**/login/selfModifyPwd/cancel', async (route) => {
    cancelled.push(route.request().postDataJSON().credential)
    await route.fulfill({ json: { code: 0 } })
  })
  await page.route('**/login/selfModifyPwd/save', (route) => {
    saves++
    return route.fulfill({ json: { code: 0 } })
  })
  await verifyIdentity(page)
  await page.getByPlaceholder('请输入新密码', { exact: true }).fill('NewPass2!')
  await page
    .getByPlaceholder('请输入确认密码', { exact: true })
    .fill('Different3!')
  await page.getByRole('button', { name: '保存新密码', exact: true }).click()
  await expect(page.getByText('两次输入的密码不一致')).toBeVisible()
  expect(saves).toBe(0)
  await page.getByRole('button', { name: '取消', exact: true }).click()
  await expect
    .poll(() => cancelled.includes('synthetic-reset-grant'))
    .toBe(true)
  await expect(page.getByPlaceholder('账号/邮箱')).toBeVisible()
})
test('grant expiry shows a blocked page until the user returns to login', async ({
  page,
}) => {
  await page.clock.install()
  await verifyIdentity(page)
  await page.clock.fastForward(120_001)
  await expect(
    page.getByRole('heading', { name: '改密授权已超时' })
  ).toBeVisible()
  await expect(page.getByText('本次授权已失效，密码未修改。')).toBeVisible()
  await expect(page.getByText('请返回登录并重新验证。')).toBeVisible()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeHidden()
  await expect(
    page.getByPlaceholder('请输入新密码', { exact: true })
  ).toHaveCount(0)
  await page.screenshot({ path: 'output/self-modify-pwd-expired.png' })
  await page.getByRole('button', { name: '返回登录', exact: true }).click()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeVisible()
  await expect(page.getByPlaceholder('密码', { exact: true })).toHaveValue('')
})

test('verification and saving reject duplicate submissions', async ({
  page,
}) => {
  let verifyCalls = 0
  let saveCalls = 0
  let releaseVerify
  let releaseSave
  const verified = new Promise((resolve) => {
    releaseVerify = resolve
  })
  const saved = new Promise((resolve) => {
    releaseSave = resolve
  })
  await page.route('**/login/selfModifyPwd/verify', async (route) => {
    verifyCalls++
    await verified
    await route.fulfill({
      json: {
        code: 0,
        data: {
          credential: 'synthetic-reset-grant',
          expiresAt: Date.now() + 120_000,
        },
      },
    })
  })
  await page.route('**/login/selfModifyPwd/save', async (route) => {
    saveCalls++
    await saved
    await route.fulfill({ json: { code: 0 } })
  })
  await login(page, {
    invalidPwd: { ...expired, selfModifyExpiresAt: Date.now() + 300_000 },
  })
  await page.getByPlaceholder('6 位验证码').fill('123456')
  await page.getByRole('button', { name: '验证并继续' }).evaluate((button) => {
    button.click()
    button.click()
  })
  await expect.poll(() => verifyCalls).toBe(1)
  await expect(
    page.getByRole('button', { name: '返回', exact: true })
  ).toBeDisabled()
  releaseVerify()
  await page.getByPlaceholder('请输入新密码', { exact: true }).fill('NewPass2!')
  await page
    .getByPlaceholder('请输入确认密码', { exact: true })
    .fill('NewPass2!')
  await page
    .getByRole('button', { name: '保存新密码', exact: true })
    .evaluate((button) => {
      button.click()
      button.click()
    })
  await expect.poll(() => saveCalls).toBe(1)
  releaseSave()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeVisible()
  expect(verifyCalls).toBe(1)
  expect(saveCalls).toBe(1)
})
test('a late verification response after timeout revokes the returned credential', async ({
  page,
}) => {
  let release
  let started = false
  const pending = new Promise((resolve) => {
    release = resolve
  })
  const cancelled = []
  await page.clock.install()
  await page.route('**/login/selfModifyPwd/verify', async (route) => {
    started = true
    await pending
    await route.fulfill({
      json: {
        code: 0,
        data: {
          credential: 'late-reset-grant',
          expiresAt: Date.now() + 120_000,
        },
      },
    })
  })
  await page.route('**/login/selfModifyPwd/cancel', async (route) => {
    cancelled.push(route.request().postDataJSON().credential)
    await route.fulfill({ json: { code: 0 } })
  })
  await login(page, {
    invalidPwd: { ...expired, selfModifyExpiresAt: Date.now() + 300_000 },
  })
  await page.getByPlaceholder('6 位验证码').fill('123456')
  await page.getByRole('button', { name: '验证并继续' }).click()
  await expect.poll(() => started).toBe(true)
  await page.clock.fastForward(300_001)
  await expect(
    page.getByRole('heading', { name: '身份验证已超时' })
  ).toBeVisible()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeHidden()
  release()
  await expect.poll(() => cancelled.includes('late-reset-grant')).toBe(true)
  await expect(
    page.getByPlaceholder('请输入新密码', { exact: true })
  ).toHaveCount(0)
})

test('MFA timeout clears the verification form and revokes the challenge immediately', async ({
  page,
}) => {
  const cancelled = []
  await page.clock.install()
  await page.route('**/login/selfModifyPwd/cancel', async (route) => {
    cancelled.push(route.request().postDataJSON().credential)
    await route.fulfill({ json: { code: 0 } })
  })
  await login(page, {
    invalidPwd: { ...expired, selfModifyExpiresAt: Date.now() + 300_000 },
  })
  await page.getByPlaceholder('6 位验证码').fill('123456')
  await page.clock.fastForward(300_001)
  await expect(
    page.getByRole('heading', { name: '身份验证已超时' })
  ).toBeVisible()
  await expect(page.getByText('本次验证已失效。')).toBeVisible()
  await expect(page.getByPlaceholder('6 位验证码')).toHaveCount(0)
  await expect(page.getByText('设置新密码', { exact: true })).toHaveCount(0)
  await expect
    .poll(() => cancelled.includes(expired.selfModifyChallenge))
    .toBe(true)
  await page.getByRole('button', { name: '返回登录', exact: true }).click()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeVisible()
})
test('a save acknowledged after timeout reports success without leaving the result page', async ({
  page,
}) => {
  let release
  let started = false
  const pending = new Promise((resolve) => {
    release = resolve
  })
  await page.clock.install()
  await page.route('**/login/selfModifyPwd/save', async (route) => {
    started = true
    await pending
    await route.fulfill({ json: { code: 0 } })
  })
  await verifyIdentity(page)
  await page.getByPlaceholder('请输入新密码', { exact: true }).fill('NewPass2!')
  await page
    .getByPlaceholder('请输入确认密码', { exact: true })
    .fill('NewPass2!')
  await page.getByRole('button', { name: '保存新密码', exact: true }).click()
  await expect.poll(() => started).toBe(true)
  await page.clock.fastForward(120_001)
  await expect(
    page.getByRole('heading', { name: '改密授权已超时' })
  ).toBeVisible()
  release()
  await expect(
    page.getByRole('heading', { name: '密码修改成功' })
  ).toBeVisible()
  await expect(page.getByText('密码已修改成功。')).toBeVisible()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeHidden()
  await page.getByRole('button', { name: '返回登录', exact: true }).click()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeVisible()
})

test('real-time idle deadlines automatically show both expiry pages without any interaction', async ({
  browser,
}) => {
  test.setTimeout(330_000)
  const mfaContext = await browser.newContext()
  const passwordContext = await browser.newContext()
  const mfaPage = await mfaContext.newPage()
  const passwordPage = await passwordContext.newPage()
  const records = {}
  async function configure(page) {
    await page.route('**/login/selfModifyPwd/cancel', (route) =>
      route.fulfill({ json: { code: 0 } })
    )
    await page.route('**/login/selfModifyPwd/verify', (route) => {
      records.passwordStartedAt = Date.now()
      records.passwordDeadline = records.passwordStartedAt + 120_000
      return route.fulfill({
        json: {
          code: 0,
          data: {
            credential: 'idle-reset-grant',
            expiresAt: records.passwordDeadline,
          },
        },
      })
    })
  }
  try {
    await configure(mfaPage)
    await configure(passwordPage)
    records.mfaStartedAt = Date.now()
    records.mfaDeadline = records.mfaStartedAt + 300_000
    await login(mfaPage, {
      invalidPwd: { ...expired, selfModifyExpiresAt: records.mfaDeadline },
    })
    await expect(mfaPage.getByPlaceholder('6 位验证码')).toHaveValue('')
    await login(passwordPage, {
      invalidPwd: { ...expired, selfModifyExpiresAt: Date.now() + 300_000 },
    })
    await passwordPage.getByPlaceholder('6 位验证码').fill('123456')
    await passwordPage.getByRole('button', { name: '验证并继续' }).click()
    await expect(
      passwordPage.getByPlaceholder('请输入新密码', { exact: true })
    ).toHaveValue('')
    await expect(
      passwordPage.getByPlaceholder('请输入确认密码', { exact: true })
    ).toHaveValue('')
    // No input, click, focus, clock change, API trigger or navigation follows either entry.
    await expect(
      passwordPage.getByRole('heading', { name: '改密授权已超时' })
    ).toBeVisible({ timeout: 130_000 })
    records.passwordObservedAt = Date.now()
    await passwordPage.screenshot({
      path: 'output/self-modify-idle-password-expired.png',
    })
    await expect(
      mfaPage.getByRole('heading', { name: '身份验证已超时' })
    ).toBeVisible({ timeout: 190_000 })
    records.mfaObservedAt = Date.now()
    await mfaPage.screenshot({
      path: 'output/self-modify-idle-mfa-expired.png',
    })
    expect(records.passwordObservedAt).toBeGreaterThanOrEqual(
      records.passwordDeadline - 500
    )
    expect(records.mfaObservedAt).toBeGreaterThanOrEqual(
      records.mfaDeadline - 500
    )
    await expect(mfaPage.getByPlaceholder('账号/邮箱')).toBeHidden()
    await expect(passwordPage.getByPlaceholder('账号/邮箱')).toBeHidden()
    console.log('REAL_IDLE_TIMEOUTS ' + JSON.stringify(records))
  } finally {
    await mfaContext.close()
    await passwordContext.close()
  }
})

test('password dialog has prototype actions and closing it revokes the credential', async ({
  page,
}) => {
  const cancelled = []
  await page.route('**/login/selfModifyPwd/cancel', async (route) => {
    cancelled.push(route.request().postDataJSON().credential)
    await route.fulfill({ json: { code: 0 } })
  })
  await verifyIdentity(page)
  const dialog = page.getByRole('dialog', { name: '设置新密码' })
  await expect(
    dialog.getByText('身份已验证。请设置新密码，然后重新登录。')
  ).toBeVisible()
  await expect(
    dialog.getByRole('button', { name: '取消', exact: true })
  ).toBeVisible()
  await expect(
    dialog.getByRole('button', { name: '保存新密码', exact: true })
  ).toBeVisible()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeVisible()
  await expect(page.getByPlaceholder('账号/邮箱')).toBeDisabled()
  await page.screenshot({
    path: 'output/self-modify-pwd-password-dialog.png',
    animations: 'disabled',
  })
  await dialog.getByLabel('Close this dialog').click()
  await expect(dialog).toHaveCount(0)
  await expect(page.getByPlaceholder('账号/邮箱')).toBeEnabled()
  await expect
    .poll(() => cancelled.includes('synthetic-reset-grant'))
    .toBe(true)
})
