import { test, expect } from '@playwright/test'

const backend = process.env.METADATA_TASK_BACKEND
const root = '/datasource/metadata/11'
test('English datasource page submits independent background tasks alongside an editor language preference', async ({
  page,
  request,
  context
}) => {
  const post = async (path, data) => {
    const response = await request.post(backend + path, {
      data,
      headers: { 'Accept-Language': 'en-US' }
    })
    expect(response.status(), path).toBe(200)
    const body = await response.text()
    return body && JSON.parse(body)
  }
  await post(root + '/tables/add', ['Orders', 'Customers'])
  await post(root + '/field', {
    tableName: 'Orders',
    fieldName: 'Customer_ID',
    businessName: '人工确认的客户编号'
  })
  await post(root + '/table', { tableName: 'Customers', description: '已确认客户登记' })
  await context.route('**/fixture-api/**', async route => {
    const url = new URL(route.request().url())
    const path = url.pathname.slice('/fixture-api'.length)
    if (path === '/datasource/getTables') {
      return route.fulfill({
        json: [
          { tableName: 'Orders', name: '销售订单' },
          { tableName: 'Customers', name: '客户登记' },
          { tableName: 'Notes', name: '日志' }
        ]
      })
    }
    await route.fulfill({ response: await route.fetch({ url: backend + path + url.search }) })
  })
  const editor = await context.newPage()
  await editor.goto('/?view=editor&language=en')
  await editor.getByTestId('dataset-sql-assistant-toggle').click()
  const input = editor.getByTestId('dataset-sql-assistant-input')
  await input
    .locator('textarea')
    .or(editor.locator('textarea[data-testid="dataset-sql-assistant-input"]'))
    .fill('For the rest of this conversation, answer in French. EDITOR_LANGUAGE_MARKER')
  await editor.getByTestId('dataset-sql-assistant-send').click()
  await expect(editor.getByText('Bien compris.', { exact: true })).toBeVisible()
  await page.goto('/?language=en')
  await page.getByRole('button', { name: 'Complete descriptions with AI' }).click()
  const drawer = page.getByRole('dialog')
  await drawer.getByRole('checkbox', { name: /Orders/ }).check()
  await drawer.getByRole('checkbox', { name: /Customers/ }).check()
  await drawer.getByRole('button', { name: 'Start task' }).click()
  const completion = 'Saved 2 descriptions. Tables completed 2, partially completed 0, unchanged 0, schema changes 0, failed 0, not processed 0.'
  await expect(page.getByText(completion, { exact: false })).toBeVisible()
  await page.getByRole('button', { name: 'Complete descriptions with AI' }).click()
  await expect(drawer.getByText(completion)).toBeVisible()
  const tables = (await (await request.get(backend + root + '/semantics')).json()).tables
  const orders = tables.find(table => table.tableName === 'Orders')
  const customers = tables.find(table => table.tableName === 'Customers')
  expect(orders).toMatchObject({ description: '记录销售订单', confirmed: false })
  expect(customers).toMatchObject({ description: '已确认客户登记', confirmed: true })
  expect((await post(root + '/semantics/detail', { tableId: orders.id })).fields).toMatchObject([
    { fieldName: 'Customer_ID', businessName: '人工确认的客户编号', confirmed: true }
  ])
  expect((await post(root + '/semantics/detail', { tableId: customers.id })).fields).toMatchObject([
    {
      fieldName: 'Id',
      businessName: '客户编号',
      confirmed: false,
      aliases: null,
      description: null
    }
  ])
  for (const [written, skipped] of [
    [1, 0],
    [0, 1]
  ]) {
    await page.goto('/?view=relations&language=en')
    await page.getByRole('button', { name: 'Discover with AI' }).click()
    await drawer.getByRole('button', { name: 'Select all' }).click()
    await drawer.getByRole('button', { name: 'Discover joins' }).click()
    const completion = `Relationships added ${written}, duplicates ${skipped}, schema changes 0, invalid 0.`
    await expect(page.getByText(completion, { exact: false })).toBeVisible()
    await page.getByRole('button', { name: 'Discover with AI' }).click()
    await expect(drawer.getByText(completion)).toBeVisible()
  }
  const relations = await (await request.get(backend + root + '/relations')).json()
  expect(relations).toHaveLength(1)
  expect(relations[0]).toMatchObject({
    name: '订单客户',
    leftTable: 'Orders',
    rightTable: 'Customers',
    conditions: [{ leftField: 'Customer_ID', rightField: 'Id' }],
    cardinality: 'MANY_TO_ONE',
    joinType: 'LEFT',
    confirmed: false,
    valid: true,
    description: '订单标注所属客户，客户表标注唯一编号，类型均为 BIGINT。尚无外键约束证据。'
  })
})

for (const code of ['task_queue_full', 'permission_unconfirmed', 'forbidden']) {
  test('a refusal received after closing the metadata drawer remains available: ' + code, async ({ page }) => {
    let release
    const pending = new Promise(resolve => { release = resolve })
    const diagnosticId = 'a'.repeat(32)
    let submissions = 0
    const failure = {
      status: code === 'task_queue_full' ? 409 : 403,
      json: { messageKey: 'i18n_ai_' + code, data: { admission: 'REJECTED', diagnosticId } }
    }
    await page.route('**/fixture-api/**', async route => {
      const path = new URL(route.request().url()).pathname.slice('/fixture-api'.length)
      if (path === '/datasource/getTables') {
        const tables = ['Orders', 'Customers', submissions ? 'New' : 'Notes']
        return route.fulfill({ json: tables.map(tableName => ({ tableName })) })
      }
      if (path === root + '/relations') return route.fulfill({ json: [] })
      if (path === root + '/ai/RELATION/status') {
        if (submissions && code === 'forbidden') {
          return route.fulfill({ status: 403, json: { messageKey: 'i18n_ai_forbidden' } })
        }
        return route.fulfill({ body: 'null' })
      }
      expect(path).toBe(root + '/ai/RELATION')
      submissions++
      await pending
      return route.fulfill(failure)
    })
    await page.goto('/?view=relations&language=en')
    const open = page.getByRole('button', { name: 'Discover with AI' })
    const drawer = page.getByRole('dialog')
    await open.click()
    await drawer.getByRole('button', { name: 'Select all' }).click()
    await drawer.getByRole('button', { name: 'Discover joins' }).click()
    await drawer.getByRole('button', { name: 'Close', exact: true }).click()
    await expect(drawer).toBeHidden()
    release()
    await open.click()
    await expect(drawer.getByText('Request not accepted')).toBeVisible()
    await expect(drawer.getByText('Diagnostic ID (request) ' + diagnosticId)).toBeVisible()
    if (code === 'forbidden') {
      await expect(drawer.getByRole('button', { name: 'Retry' })).toBeVisible()
      await expect(drawer.getByRole('checkbox')).toHaveCount(0)
    } else {
      await expect(drawer.getByText('Selected 2 / 3')).toBeVisible()
      await expect(drawer.getByRole('checkbox', { name: /New/ })).not.toBeChecked()
      if (code === 'permission_unconfirmed') {
        await expect(drawer.getByText(/Access permissions could not be verified/)).toBeVisible()
      }
    }
    await page.evaluate(() => {
      document.execCommand = command => {
        if (command !== 'copy') return false
        window.copiedNumber = document.activeElement.value
        return true
      }
    })
    await drawer.getByRole('button', { name: 'Copy diagnostic ID' }).click()
    expect(await page.evaluate(() => window.copiedNumber)).toBe(diagnosticId)
    await page.evaluate(() => window.aiSwitchUser('workspace'))
    await expect(drawer).toBeHidden()
    await open.click()
    await expect(drawer.getByText('Request not accepted')).toHaveCount(0)
    await expect(drawer.getByText(diagnosticId, { exact: false })).toHaveCount(0)
    if (code !== 'forbidden') await expect(drawer.getByText('Selected 0 / 3')).toBeVisible()
    expect(submissions).toBe(1)
  })
}
