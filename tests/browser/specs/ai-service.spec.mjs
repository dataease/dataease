import { test, expect } from '@playwright/test'
import { readFileSync } from 'node:fs'
import { createCipheriv, randomBytes } from 'node:crypto'

const productRadioRule = readFileSync(
  new URL('../../../core/core-frontend/src/style/index.less', import.meta.url),
  'utf8'
).match(/\.ed-radio\s*\{[^}]+\}/)[0]

const makeModel = (id, name, extra = {}) => ({
  id,
  name,
  provider: 'OPENAI_COMPATIBLE',
  baseUrl: 'https://model.invalid/v1',
  modelIdentifier: id === '1001' ? 'general-chat' : 'finance-chat',
  keyConfigured: true,
  enabled: true,
  validated: true,
  configRevision: 1,
  rowVersion: 0,
  processingLocation: 'UNKNOWN',
  processingNote: '',
  lastTestStatus: 'PASSED',
  lastTestTime: 1792632600000,
  organizationReferences: 0,
  historicalOrganizationReferences: 0,
  organizationNames: [],
  systemDefault: false,
  ...extra
})
const auditStartedAt = Date.now() - 420
const auditSummary = {
  executionId: 'synthetic-audit-execution',
  actorId: '51',
  actorName: '审计测试用户',
  actorAccount: 'audit-fixture',
  feature: 'dataset-sql',
  resourceId: '901',
  resourceName: '审计测试数据集',
  modelId: '1001',
  modelIdentifier: 'general-chat',
  startedAt: auditStartedAt,
  runStartedAt: auditStartedAt + 120,
  finishedAt: auditStartedAt + 420,
  durationMillis: 420,
  status: 'COMPLETED',
  tokenUsage: { coverage: 'COMPLETE', totalTokens: '42', modelRequests: 1, reportedRequests: 1 }
}
const auditEntry = {
  id: '7001',
  sequence: 1,
  stepId: 'synthetic-logical-step',
  kind: 'MODEL',
  status: 'SUCCEEDED',
  startedAt: auditSummary.startedAt,
  finishedAt: auditSummary.finishedAt,
  durationMillis: auditSummary.durationMillis,
  modelId: auditSummary.modelId,
  modelIdentifier: auditSummary.modelIdentifier,
  tokenUsage: auditSummary.tokenUsage
}
const auditToolEntry = {
  id: '7002',
  sequence: 2,
  kind: 'TOOL',
  toolName: 'search_registered_tables',
  status: 'SUCCEEDED',
  durationMillis: 60
}
const auditExecutionPath = `/ai/audit/${auditSummary.executionId}`
const auditQuestion = 'synthetic user question'
const auditAnswer = 'synthetic audit response'
const auditTables = [
  {
    name: 'synthetic_orders',
    comment: 'Order data',
    fields: [{ name: 'order_id', type: 'BIGINT', comment: 'Order key' }]
  }
]
const auditRequest = {
  model: auditSummary.modelIdentifier,
  messages: [
    { role: 'system', content: 'synthetic system instruction' },
    {
      role: 'user',
      content: JSON.stringify({
        currentTarget: {
          resourceId: auditSummary.resourceId,
          resourceName: auditSummary.resourceName
        },
        generationBasis: { kind: 'NONE', number: null, matchesDraft: true },
        userMessage: auditQuestion
      })
    },
    { role: 'user', content: JSON.stringify(auditTables) }
  ]
}
const auditUsage = '{"total_tokens":42,"rate":0.1234567890123456789}'
const auditToolResponse = '{"matches":["synthetic_orders"],"matches":[]}'
const auditStream =
  'id: 7\nevent: message\n' +
  [
    { choices: [{ index: 0, delta: { role: 'assistant', content: 'synthetic ' } }] },
    { choices: [{ index: 0, delta: { content: 'audit response' } }] }
  ]
    .map(frame => `data: ${JSON.stringify(frame)}\n\n`)
    .concat('data: [DONE]\n\n')
    .join('')
const defaults = {
  modelIdleTimeoutSeconds: 180,
  interactiveTimeoutSeconds: 600,
  backgroundTimeoutSeconds: 1800,
  maxModelRequests: 30,
  maxInputChars: 0,
  maxInputCharsText: '0',
  maxOutputTokens: 0,
  maxOutputTokensText: '0',
  interactiveMaxRunning: 20,
  interactiveMaxWaitSeconds: 30,
  taskScheduling: { maxRunning: 5, maxQueued: 200, maxQueuedPerUser: 20, maxWaitSeconds: 1800 },
  recovery: { stepRetries: 2, attemptRetries: 3, initialDelayMillis: 1000 },
  retention: { auditDays: 30, deliveryDays: 7 }
}
let state
let requests

test.beforeEach(async ({ page }) => {
  requests = []
  state = {
    auditSummary,
    auditRequest,
    auditEntries: [auditEntry],
    settings: {
      enabled: true,
      defaultModelId: '1001',
      allowSamples: false,
      ...defaults,
      defaults,
      requestTimeoutSeconds: 60,
      maxInputCharsText: '30000',
      maxOutputTokensText: '4096',
      maxInputChars: 30000,
      maxModelRequests: 12,
      maxOutputTokens: 4096,
      interactiveConcurrency: 5,
      backgroundConcurrency: 2,
      revision: 1,
      rowVersion: 0,
      persistedRevision: 1,
      appliedRevision: 1,
      runtimeState: 'ACTIVE',
      taskScheduling: { maxRunning: 2, maxQueued: 100, maxQueuedPerUser: 10, maxWaitSeconds: 300 },
      organizationPolicyAvailable: true
    },
    models: [
      makeModel('1001', '通用模型', { systemDefault: true }),
      makeModel('1002', '财务内网模型', {
        organizationReferences: 1,
        organizationNames: ['财务部']
      }),
      makeModel('1003', '测试模型', {
        enabled: false,
        validated: false,
        lastTestStatus: 'UNTESTED',
        lastTestTime: null
      })
    ],
    orgs: [
      {
        id: '21',
        name: '销售部',
        parentName: '总部',
        mode: 'INHERIT',
        modelId: null,
        rowVersion: null,
        effectiveModel: '通用模型'
      },
      {
        id: '22',
        name: '财务部',
        parentName: '总部',
        mode: 'SPECIFIED',
        modelId: '1002',
        rowVersion: 0,
        effectiveModel: '财务内网模型'
      },
      {
        id: '23',
        name: '运营部',
        parentName: '总部',
        mode: 'DISABLED',
        modelId: null,
        rowVersion: 0,
        effectiveModel: null,
        unavailableReason: 'organization_disabled'
      }
    ]
  }
  await page.route('**/fixture-api/**', async (route) => {
    const request = route.request(),
      url = new URL(request.url()),
      path = url.pathname.replace('/fixture-api', '')
    const body = request.postDataJSON()
    const params = Object.fromEntries(url.searchParams)
    requests.push({ path, method: request.method(), body, params })
    let result = null
    if (path === '/ai/settings') {
      if (request.method() === 'POST') {
        Object.assign(state.settings, body)
        state.models.forEach((model) => {
          model.systemDefault = model.id === body.defaultModelId
        })
      }
      result = state.settings
    } else if (path.endsWith('/impact'))
      result = {
        token: 'synthetic-impact',
        systemDefault: path.includes('/settings/') || path.includes('1001'),
        organizationCount: state.settings.organizationPolicyAvailable ? 2 : 0,
        organizations: state.settings.organizationPolicyAvailable ? ['销售部', '研发部'] : []
      }
    else if (path === '/ai/models/drafts') result = { id: '2001', draftHandle: 'synthetic-draft' }
    else if (path === '/ai/models/discover') result = ['general-chat', 'reasoning-chat']
    else if (path === '/ai/models/test' || path.endsWith('/test'))
      result = { basic: true, structured: true, errorCode: null, testProof: 'synthetic-proof' }
    else if (path === '/ai/models' && request.method() === 'POST') {
      result = makeModel(body.id, body.name, { ...body })
      state.models.push(result)
    } else if (path === '/ai/models') {
      const term = url.searchParams.get('search') || ''
      const items = state.models.filter((m) => (m.name + m.modelIdentifier).includes(term))
      result = { items, total: items.length }
    } else if (path === '/sensitive/reveal') {
      if (body.password !== 'synthetic-password') {
        await route.fulfill({ status: 403, json: {} })
        return
      }
      const iv = randomBytes(12)
      const cipher = createCipheriv('aes-256-gcm', Buffer.from(body.responseKey, 'base64'), iv)
      cipher.setAAD(Buffer.from('dataease:sensitive-reveal:v1'))
      const encrypted = Buffer.concat([
        cipher.update('saved-synthetic-key', 'utf8'),
        cipher.final(),
        cipher.getAuthTag()
      ])
      result = { iv: iv.toString('base64'), ciphertext: encrypted.toString('base64') }
    } else if (path === '/ai/org-policies') {
      const term = url.searchParams.get('search') || ''
      const items = state.orgs.filter((o) => o.name.includes(term))
      result = { items, total: items.length, available: true }
    } else if (path === '/ai/audit') {
      const keyword = (params.keyword ?? '').toLowerCase()
      const matches = (state.auditRows ?? [state.auditSummary]).filter(
        row =>
          (!keyword ||
            [
              row.executionId,
              row.taskId,
              row.actorName,
              row.actorAccount,
              row.resourceName,
              row.resourceId
            ].some(value => String(value ?? '').toLowerCase().includes(keyword))) &&
          (!params.feature || row.feature === params.feature) &&
          (!params.status || row.status === params.status) &&
          (!params.modelId || row.modelId === params.modelId) &&
          (!params.modelIdentifier || row.modelIdentifier === params.modelIdentifier)
      )
      const pageNumber = Number(params.page)
      const pageSize = Number(params.pageSize)
      const start = (pageNumber - 1) * pageSize
      result = {
        items: matches.slice(start, start + pageSize),
        total: matches.length,
        page: pageNumber,
        pageSize,
        options: {
          organizations: [],
          features: [state.auditSummary.feature],
          models: state.auditModels ?? [
            { id: auditSummary.modelId, label: auditSummary.modelIdentifier }
          ],
          modelIdentifiers: [state.auditSummary.modelIdentifier],
          statuses: [auditSummary.status]
        }
      }
    } else if (path === '/ai/audit/lookup') {
      result = params.number === state.auditSummary.executionId ? [state.auditSummary] : []
    } else if (path === `${auditExecutionPath}/summary`) {
      result = state.auditSummary
    } else if (path === `${auditExecutionPath}/entries`) {
      result = {
        items: state.auditEntries,
        total: state.auditEntries.length,
        page: Number(params.page),
        pageSize: Number(params.pageSize),
        missingEntries: 0
      }
    } else if (path === `${auditExecutionPath}/entries/${auditEntry.id}`) {
      result = {
        requestBody: JSON.stringify(state.auditRequest),
        responseBody: state.auditResponse ?? auditStream,
        usageJson: auditUsage
      }
    } else if (path === `${auditExecutionPath}/entries/${auditToolEntry.id}`) {
      result = state.auditToolEvidence ?? {
        requestBody: JSON.stringify({
          name: auditToolEntry.toolName,
          arguments: { terms: 'synthetic orders lookup' }
        }),
        responseBody: auditToolResponse,
        usageJson: null
      }
    } else if (path === '/ai/org-policies/batch') result = {}
    else if (path.match(/\/ai\/models\/\d+$/)) {
      result = state.models.find((m) => m.id === path.split('/').pop())
      if (request.method() === 'POST') Object.assign(result, body)
    } else result = {}
    await route.fulfill({ json: result })
  })
  await page.goto('/')
  await expect(page.getByRole('button', { name: '新增模型', exact: true })).toBeEnabled()
})

const openNew = async (page) => {
  await page.getByRole('button', { name: '新增模型', exact: true }).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByPlaceholder('例如：通用分析模型')).toBeVisible()
  await dialog.getByPlaceholder('https://api.example.com/v1').fill('https://mock.invalid/v1')
  await dialog.getByPlaceholder('请输入 API Key').fill('synthetic-not-a-secret')
  return dialog
}

test('完整必填项无需测试即可保存，发送草稿句柄且不伪造测试证明', async ({ page }) => {
  const dialog = await openNew(page)
  await dialog.getByPlaceholder('例如：通用分析模型').fill('未测试模型')
  await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
  await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
  const save = dialog.getByRole('button', { name: '保存', exact: true })
  await expect(save).toBeEnabled()
  for (const address of [
    'invalid',
    'https:invalid',
    'https://model.invalid:',
    'https://model.invalid/v1?secret=x',
    'https://user@model.invalid/v1',
    'ftp://model.invalid',
    'http://model.invalid:0'
  ]) {
    await dialog.getByPlaceholder('https://api.example.com/v1').fill(address)
    await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
    await expect(save).toBeDisabled()
  }
  await dialog.getByPlaceholder('https://api.example.com/v1').fill('https://model.invalid/v1')
  await dialog.getByPlaceholder('请输入 API Key').fill('   ')
  await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
  await expect(save).toBeDisabled()
  await dialog.getByPlaceholder('请输入 API Key').fill('synthetic-key')
  await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
  await save.click()
  await expect(dialog).not.toBeVisible()
  const request = requests.find((r) => r.path === '/ai/models' && r.method === 'POST')
  expect(request.body.draftHandle).toBe('synthetic-draft')
  expect(request.body.testProof).toBeUndefined()
  expect(
    requests.filter((r) => ['/ai/models/test', '/ai/models/discover'].includes(r.path))
  ).toHaveLength(0)
})

for (const failure of ['timeout', 'provider_authentication'])
  test(`测试失败仍可保存 ${failure}`, async ({ page }) => {
    const dialog = await openNew(page)
    await dialog.getByPlaceholder('例如：通用分析模型').fill('失败后保存')
    await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
    await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
    await page.route('**/fixture-api/ai/models/test', (route) =>
      route.fulfill({
        json: {
          basic: false,
          structured: false,
          errorCode: failure,
          testProof: null
        }
      })
    )
    await dialog.getByRole('button', { name: '测试模型', exact: true }).click()
    await expect(dialog.getByRole('status')).toHaveText('测试失败')
    await dialog.getByRole('button', { name: '保存', exact: true }).click()
    await expect(dialog).not.toBeVisible()
    expect(
      requests.find((r) => r.path === '/ai/models' && r.method === 'POST').body.testProof
    ).toBeUndefined()
  })

test('测试证明到期后仍能保存完整配置', async ({ page }) => {
  await page.clock.install()
  const dialog = await openNew(page)
  await dialog.getByPlaceholder('例如：通用分析模型').fill('到期后保存')
  await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
  await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
  await dialog.getByRole('button', { name: '测试模型', exact: true }).click()
  await expect(dialog.getByRole('status')).toHaveText('测试通过')
  await page.clock.fastForward(9 * 60 * 1000 + 1)
  await expect(dialog.getByRole('status')).toHaveCount(0)
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  expect(
    requests.find((r) => r.path === '/ai/models' && r.method === 'POST').body.testProof
  ).toBeUndefined()
})

test('未测试模型可以编辑，已验证模型改连接有失效提示且允许保存', async ({ page }) => {
  await page
    .getByRole('row')
    .filter({ hasText: '测试模型' })
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  let dialog = page.getByRole('dialog')
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeEnabled()
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  await page
    .getByRole('row')
    .filter({ hasText: '通用模型' })
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  dialog = page.getByRole('dialog')
  await dialog.getByPlaceholder('https://api.example.com/v1').fill('https://changed.invalid/v1')
  await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
  await dialog.getByPlaceholder('请输入模型标识').fill('changed-model')
  await expect(dialog.locator('.ed-alert--warning')).toContainText('现有引用将暂时不可用')
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  expect(
    requests.find((r) => r.path === '/ai/models/1001' && r.method === 'POST').body.apiKey
  ).toBe('')
})

test('已启用模型修改连接未测试保存后状态显示暂不可用且开关关闭', async ({ page }) => {
  state.models[0] = makeModel('1001', '通用模型', {
    systemDefault: true,
    enabled: true,
    validated: false,
    lastTestStatus: 'UNTESTED',
    lastTestTime: null
  })
  await page.reload()
  const row = page.getByRole('row').filter({ hasText: '通用模型' }).first()
  await expect(row).toContainText('暂不可用')
  await expect(row).not.toContainText('已启用')
  const statusSwitch = row.getByRole('switch')
  await expect(statusSwitch).not.toBeChecked()
  await expect(statusSwitch).toBeDisabled()
  await row.locator('.ed-switch').hover()
  await expect(page.getByRole('tooltip')).toContainText('当前配置尚未通过测试，暂不可用。请先测试模型。')
})

test('模型抽屉使用标准必填标记和密码输入，手动切换位于模型标识字段', async ({ page }) => {
  const dialog = await openNew(page)
  const field = dialog.locator('.ai-identifier-field')
  await expect(field).toHaveClass(/is-required/)
  await expect(field.locator('.ai-required')).toHaveCount(0)
  const toggle = dialog.getByRole('button', { name: '手动输入', exact: true })
  const fieldBox = await field.boundingBox()
  const toggleBox = await toggle.boundingBox()
  expect(toggleBox.y).toBeGreaterThanOrEqual(fieldBox.y)
  expect(toggleBox.y + toggleBox.height).toBeLessThanOrEqual(fieldBox.y + fieldBox.height)
  const key = dialog.getByPlaceholder('请输入 API Key')
  await expect(key).toHaveAttribute('type', 'password')
  await dialog.locator('.ed-input__password').click()
  await expect(key).toHaveAttribute('type', 'text')
  await dialog.locator('.ed-input__password').click()
  await expect(key).toHaveAttribute('type', 'password')
})

test('AI 目录兼容旧入口并支持调用记录筛选', async ({ page }) => {
  const errors = []
  page.on('pageerror', (error) => errors.push(error.message))
  await page.goto('/?view=ai-menu')
  await expect(page.getByRole('button', { name: '新增模型', exact: true })).toBeVisible()
  await expect(page.locator('.ai-service-page h1')).toHaveCSS('font-size', '20px')
  await expect(page.locator('.ai-service-page')).toHaveCSS('padding', '0px')
  await expect
    .poll(() => page.evaluate(() => window.aiRoute()))
    .toBe('/sys-setting/ai-service/models')
  await page.evaluate(() => window.aiNavigate('ai-records'))
  await expect(page.getByRole('heading', { name: '调用记录', exact: true })).toBeVisible()
  await expect(page.locator('.ai-records-page h1')).toHaveCSS('font-size', '20px')
  await expect(page.locator('.ai-records-page')).toHaveCSS('padding', '0px')
  const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  await expect(row).toContainText(auditSummary.resourceName)
  await expect(row).toContainText('42（完整）')
  await page.screenshot({ path: 'output/ai-records.png' })

  const search = page.getByRole('textbox', {
    name: '搜索编号、姓名、账号、数据集或数据源名称',
    exact: true
  })
  await expect(search).toBeVisible()
  await page.locator('.ai-records-date-preset').click()
  await expect(page.getByRole('option')).toHaveText([
    '过去 7 天',
    '过去 30 天',
    '今天',
    '自定义日期'
  ])
  await page.getByRole('option', { name: '过去 30 天', exact: true }).click()
  await expect
    .poll(() => requests.filter(r => r.path === '/ai/audit').at(-1).params)
    .toMatchObject({ page: '1' })
  await search.fill('没有匹配的调用人')
  await search.press('Enter')
  await expect(
    page.getByText('当前筛选条件下没有可查看的调用记录', { exact: true })
  ).toBeVisible()
  expect(requests.filter(r => r.path === '/ai/audit').at(-1)).toMatchObject({
    method: 'GET',
    params: { page: '1', keyword: '没有匹配的调用人' }
  })
  expect(errors).toEqual([])
})

test('调用记录列表优先展示数据集，详情同时展示数据源并区分资源状态', async ({ page }) => {
  const dataset = {
    id: auditSummary.resourceId,
    status: 'AVAILABLE',
    path: '销售部 / ' + '多级目录 / '.repeat(20) + auditSummary.resourceName
  }
  const datasource = { id: '902', status: 'AVAILABLE', path: '生产 / 订单库' }
  state.auditSummary = { ...auditSummary, dataset, datasource }
  state.auditRows = [
    state.auditSummary,
    { ...auditSummary, executionId: 'source', datasource },
    {
      ...auditSummary,
      executionId: 'new',
      dataset: { id: null, path: null, status: 'UNSAVED' },
      datasource
    },
    {
      ...auditSummary,
      executionId: 'deleted',
      dataset: { id: '9007199254740993', path: null, status: 'DELETED' }
    },
    {
      ...auditSummary,
      executionId: 'forbidden',
      datasource: { id: '903', path: null, status: 'FORBIDDEN' }
    }
  ]
  await page.goto('/?view=ai-menu&access=records')
  const rows = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  const datasetLabel = '数据集：' + dataset.path
  const datasourceLabel = '数据源：' + datasource.path
  await expect(rows.locator('.ai-audit-resource')).toHaveText([
    datasetLabel,
    datasourceLabel,
    '新建数据集（未保存）',
    '数据集：9007199254740993（已删除）',
    '数据源：903（无访问权限）'
  ])
  const resource = rows.first().locator('.ai-audit-resource')
  await expect(resource).toHaveAttribute('title', datasetLabel)
  await expect(rows.last()).not.toContainText(auditSummary.resourceName)
  await rows.first().getByRole('button', { name: '查看详情' }).click()
  const drawer = page.getByRole('dialog', { name: '调用详情' })
  const resources = drawer.locator('.ai-audit-resource')
  await expect(resources).toHaveText([datasetLabel, datasourceLabel])
  await expect(resources.first()).toHaveAttribute('title', datasetLabel)
})

test('调用记录按模型名称和标识搜索，按模型 ID 筛选并展示每步模型', async ({ page }) => {
  state.auditSummary = { ...auditSummary, modelName: '通用模型' }
  state.auditEntries = [{ ...auditEntry, modelName: '通用模型' }]
  state.auditModels = [
    { id: '1001', label: '通用模型', modelIdentifier: 'current-chat' },
    { id: '1002', label: '财务内网模型', modelIdentifier: 'finance-chat' }
  ]
  await page.goto('/?view=ai-menu&access=records')
  const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  await expect(row).toContainText('通用模型')
  await expect(row).toContainText('general-chat')
  await page.locator('.ai-records-filter-button').click()
  const drawer = page.getByRole('dialog', { name: '筛选条件', exact: true })
  const model = drawer.getByRole('combobox', { name: '模型', exact: true })
  const options = page.getByRole('option')
  await model.click()
  await model.fill('财务')
  await expect.poll(() => options.allInnerTexts()).toEqual(['财务内网模型\nfinance-chat'])
  await model.fill('general-chat')
  await expect(options).toHaveCount(0)
  await model.fill('CURRENT')
  await expect.poll(() => options.allInnerTexts()).toEqual(['通用模型\ncurrent-chat'])
  await options.click()
  await expect(drawer.getByText('通用模型', { exact: true })).toBeVisible()
  await expect(drawer).not.toContainText('current-chat')
  const identifier = drawer.getByRole('combobox', { name: '模型标识', exact: true })
  await identifier.click()
  await identifier.fill('general')
  await page.getByRole('option', { name: 'general-chat', exact: true }).click()
  await drawer.getByRole('button', { name: '查询', exact: true }).click()
  await expect(drawer).toBeHidden()
  await expect
    .poll(() => requests.filter(r => r.path === '/ai/audit').at(-1).params)
    .toMatchObject({ modelId: '1001', modelIdentifier: 'general-chat' })
  await row.getByRole('button', { name: '查看详情', exact: true }).click()
  const detail = page.getByRole('dialog', { name: '调用详情' })
  await expect(detail.locator('.ai-audit-overview')).toContainText('通用模型 · general-chat')
  await expect(detail.locator('.ai-audit-evidence-context')).toContainText('通用模型 · general-chat')
  await detail.getByRole('tab', { name: '技术详情', exact: true }).click()
  const fields = detail.locator('.ai-audit-step-fields')
  await expect(fields).toContainText('模型名称通用模型')
  await expect(fields).toContainText('模型标识general-chat')
})

test('调用记录可切换未调用和已删除的模型，重置后恢复全部选项', async ({ page }) => {
  state.auditModels = [
    { id: '1003', label: '未调用模型', modelIdentifier: 'unused-chat' },
    { id: '1004', label: 'same-chat', modelIdentifier: 'same-chat' },
    { id: '1001', label: '未调用模型', modelIdentifier: 'general-chat', deleted: true },
    { id: '1005', label: 'legacy-chat', deleted: true }
  ]
  await page.goto('/?view=ai-menu&access=records')
  const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  await expect(row).toBeVisible()
  requests = []
  const filterButton = page.locator('.ai-records-filter-button')
  const options = page.getByRole('option')
  const labels = [
    '未调用模型unused-chat',
    'same-chat',
    '未调用模型（已删除）general-chat',
    'legacy-chat（已删除）'
  ]
  const openDrawer = async () => {
    await filterButton.click()
    return page.getByRole('dialog', { name: '筛选条件', exact: true })
  }
  let drawer = await openDrawer()
  let model = drawer.getByRole('combobox', { name: '模型', exact: true })
  await model.click()
  await model.fill('unused')
  await expect(options).toHaveText([labels[0]])
  await options.click()
  await drawer.getByRole('button', { name: '查询', exact: true }).click()
  await expect(drawer).toBeHidden()
  await expect(page.getByText('当前筛选条件下没有可查看的调用记录')).toBeVisible()
  expect(requests.at(-1).params.modelId).toBe('1003')

  drawer = await openDrawer()
  model = drawer.getByRole('combobox', { name: '模型', exact: true })
  await model.click()
  await expect(options).toHaveText(labels)
  await model.fill('general')
  await expect(options).toHaveText([labels[2]])
  await options.click()
  await expect(drawer.getByText('未调用模型（已删除）', { exact: true })).toBeVisible()
  await drawer.getByRole('button', { name: '查询', exact: true }).click()
  await expect(drawer).toBeHidden()
  await expect(row).toBeVisible()
  await expect(filterButton).toContainText('筛选(1)')
  expect(requests.at(-1).params.modelId).toBe('1001')

  drawer = await openDrawer()
  await drawer.getByRole('button', { name: '重置', exact: true }).click()
  await expect(drawer).toBeHidden()
  await expect(filterButton).toHaveText('筛选')
  await expect.poll(() => requests.at(-1).params.modelId).toBeUndefined()
  drawer = await openDrawer()
  await expect(drawer.getByText('全部模型', { exact: true })).toBeVisible()
  model = drawer.getByRole('combobox', { name: '模型', exact: true })
  await model.click()
  await expect(options).toHaveText(labels)
  expect(requests.every(r => r.path === '/ai/audit')).toBe(true)
})

test('调用记录重复查询刷新当前页，修改条件或重置后回到第一页', async ({ page }) => {
  state.auditRows = Array.from({ length: 21 }, (_, index) => ({
    ...auditSummary,
    executionId: `execution-${index}`,
    resourceName: `测试资源 ${index + 1}`
  }))
  await page.goto('/?view=ai-menu&access=records')
  const first = page.getByText('测试资源 1', { exact: true })
  const updated = page.getByText('更新后的资源', { exact: true })
  const secondPage = page.locator('.ai-records-pagination').getByText('2', { exact: true })
  const filterButton = page.locator('.ai-records-filter-button')
  const openFilters = async () => {
    await filterButton.click()
    return page.getByRole('dialog', { name: '筛选条件', exact: true })
  }
  await expect(first).toBeVisible()
  await expect(page.getByRole('button', { name: '刷新', exact: true })).toHaveCount(0)
  await secondPage.click()
  await expect(page.getByText('测试资源 21', { exact: true })).toBeVisible()
  state.auditRows[20].resourceName = '更新后的资源'
  let drawer = await openFilters()
  await drawer.getByRole('button', { name: '查询', exact: true }).click()
  await expect(drawer).toBeHidden()
  await expect(updated).toBeVisible()
  expect(requests.filter(r => r.path === '/ai/audit').at(-1).params.page).toBe('2')

  drawer = await openFilters()
  await drawer.getByRole('button', { name: '重置', exact: true }).click()
  await expect(drawer).toBeHidden()
  await expect(first).toBeVisible()

  await secondPage.click()
  await expect(updated).toBeVisible()
  const search = page.getByRole('textbox', {
    name: '搜索编号、姓名、账号、数据集或数据源名称',
    exact: true
  })
  await search.fill(auditSummary.actorName)
  await search.press('Enter')
  await expect(first).toBeVisible()
  expect(requests.filter(r => r.path === '/ai/audit').at(-1).params).toMatchObject({
    page: '1',
    keyword: auditSummary.actorName
  })
})

test('仅有调用记录菜单时支持按编号搜索和查看证据，不请求配置 API', async ({ page }) => {
  requests = []
  await page.goto('/?view=ai-menu&access=records')
  await expect(page.getByRole('heading', { name: '调用记录', exact: true })).toBeVisible()
  await expect
    .poll(() => page.evaluate(() => window.aiRoute()))
    .toBe('/sys-setting/ai-service/records')
  await expect(page.getByRole('row').filter({ hasText: auditSummary.actorName })).toBeVisible()
  const search = page.getByRole('textbox', {
    name: '搜索编号、姓名、账号、数据集或数据源名称',
    exact: true
  })
  const unknownNumber = '00000000000000000000000000000000'
  await search.fill(unknownNumber)
  await search.press('Enter')
  await expect(
    page.getByText('当前筛选条件下没有可查看的调用记录', { exact: true })
  ).toBeVisible()
  await search.fill(auditSummary.executionId)
  await search.press('Enter')
  const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  await expect(row).toBeVisible()
  await row.getByRole('button', { name: '查看详情', exact: true }).click()
  const drawer = page.getByRole('dialog', { name: '调用详情' })
  await expect(drawer).toBeVisible()
  const executionNumber = drawer.getByText(auditSummary.executionId, { exact: true })
  await expect(executionNumber).toBeHidden()
  await drawer.getByRole('button', { name: '执行摘要', exact: true }).click()
  await expect(drawer.getByText('排队耗时', { exact: true })).toBeVisible()
  await expect(drawer.getByText('120 毫秒', { exact: true })).toBeVisible()
  await expect(drawer.getByText('运行耗时', { exact: true })).toBeVisible()
  await expect(drawer.getByText('300 毫秒', { exact: true })).toBeVisible()
  await expect(executionNumber).toBeVisible()
  await expect(drawer.getByRole('heading', { name: /模型请求/ })).toBeVisible()
  const evidencePath = `${auditExecutionPath}/entries/${auditEntry.id}`
  const readable = drawer.getByRole('region', { name: '可读', exact: true })
  const conversation = drawer.getByRole('region', { name: '对话', exact: true })
  await expect(conversation.getByRole('heading', { name: '用户', exact: true })).toBeVisible()
  await expect(conversation.getByText(auditQuestion, { exact: true })).toBeVisible()
  await expect(conversation).not.toContainText(
    /userMessage|generationBasis|currentTarget|synthetic_orders/
  )
  await expect(drawer.getByRole('tab')).toHaveCount(3)
  const logicalStep = drawer.getByText(auditEntry.stepId, { exact: true })
  await expect(logicalStep).toBeHidden()
  await expect(readable.getByText('synthetic system instruction', { exact: true })).toBeVisible()
  await expect(readable.getByText('generationBasis', { exact: true })).toBeVisible()
  await expect(readable).not.toContainText(auditQuestion)
  const formats = drawer.getByRole('radiogroup', { name: '正文视图' })
  await expect(formats.getByRole('radio')).toHaveCount(2)
  await expect(formats.getByText('原文', { exact: true })).toHaveCount(0)
  const body = drawer.locator('pre.ai-audit-body')
  await formats.getByText('JSON', { exact: true }).click()
  await expect(body).toHaveJSProperty('textContent', JSON.stringify(auditRequest, null, 2))
  await formats.getByText('可读', { exact: true }).click()
  await drawer.getByRole('tab', { name: '响应', exact: true }).click()
  await expect(conversation.getByRole('heading', { name: '助手', exact: true })).toBeVisible()
  await expect(conversation.getByText(auditAnswer, { exact: true })).toBeVisible()
  await formats.getByText('JSON', { exact: true }).click()
  await expect(body).toHaveJSProperty('textContent', auditStream)
  await drawer.getByRole('tab', { name: '技术详情', exact: true }).click()
  await expect(logicalStep).toBeVisible()
  await expect(body).toHaveJSProperty('textContent', auditUsage)
  await formats.getByText('可读', { exact: true }).click()
  await expect(readable).toContainText(auditUsage)
  expect(requests.filter(r => r.path === '/ai/audit').map(r => r.params.keyword)).toEqual([
    undefined,
    unknownNumber,
    auditSummary.executionId
  ])
  expect(requests.map(r => r.path)).toEqual([
    '/ai/audit',
    '/ai/audit',
    '/ai/audit',
    `${auditExecutionPath}/summary`,
    `${auditExecutionPath}/entries`,
    evidencePath
  ])
})

for (const { scenario, failureCode, taskDiagnostics, reason } of [
  {
    scenario: '达到模型请求次数上限',
    failureCode: 'step_limit',
    reason: '本次执行已达到模型请求次数上限，无法继续请求模型。'
  },
  {
    scenario: '连接中断',
    failureCode: 'connection_interrupted',
    reason: '连接中断，本次执行未能完成。'
  },
  {
    scenario: '供应商请求超时',
    failureCode: 'provider_request_timeout',
    taskDiagnostics: { stage: 'MODEL', httpStatus: 408 },
    reason: '模型服务报告请求超时，请稍后重试。'
  },
  {
    scenario: '供应商网关超时',
    failureCode: 'provider_gateway_timeout',
    taskDiagnostics: { stage: 'MODEL', httpStatus: 504 },
    reason: '模型网关等待服务响应超时，请稍后重试。'
  },
  {
    scenario: '未记录原因',
    failureCode: null,
    reason: '这次执行未记录具体失败原因。'
  },
  {
    scenario: '仅记录泛化错误代码',
    failureCode: 'upstream_failed',
    reason: '无法从这条执行记录确认具体失败原因。'
  }
]) {
  test(`调用步骤均成功时仍显示执行失败原因（${scenario}）`, async ({ page }) => {
    state.auditSummary = { ...auditSummary, status: 'FAILED', failureCode, taskDiagnostics }
    state.auditEntries = [auditEntry, auditToolEntry]
    await page.goto('/?view=ai-menu&access=records')
    const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
    await expect(row).toContainText(reason)
    await row.getByRole('button', { name: '查看详情', exact: true }).click()
    const drawer = page.getByRole('dialog', { name: '调用详情' })
    const summary = drawer.getByRole('region', { name: '执行摘要', exact: true })
    await expect(summary.getByRole('button', { name: '执行摘要', exact: true })).toHaveAttribute(
      'aria-expanded',
      'false'
    )
    const failure = summary.getByRole('alert')
    await expect(failure.getByText('执行失败', { exact: true })).toBeVisible()
    await expect(failure).toContainText(reason)
    await expect(summary.getByText(auditSummary.executionId, { exact: true })).toBeVisible()
    if (taskDiagnostics) {
      await expect(summary.getByText('模型调用', { exact: true })).toBeVisible()
      await expect(summary.getByText(failureCode, { exact: true })).toBeVisible()
      await expect(
        summary.getByText(String(taskDiagnostics.httpStatus), { exact: true })
      ).toBeVisible()
    }
    const steps = drawer.getByRole('navigation', { name: '调用步骤' })
    await expect(steps.getByRole('button', { name: /成功/ })).toHaveCount(2)
    await expect(steps.getByRole('button', { name: /失败/ })).toHaveCount(0)
  })
}

test('已取消的执行显示取消原因', async ({ page }) => {
  state.auditSummary = {
    ...auditSummary,
    status: 'CANCELLED',
    cancellationReason: 'USER_CANCELLED',
    failureCode: 'forbidden'
  }
  await page.goto('/?view=ai-menu&access=records')
  const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  await row.getByRole('button', { name: '查看详情', exact: true }).click()
  const drawer = page.getByRole('dialog', { name: '调用详情' })
  const summary = drawer.getByRole('region', { name: '执行摘要', exact: true })
  await expect(summary.getByText('用户主动取消', { exact: true })).toBeVisible()
  await expect(summary.getByText('失败原因', { exact: true })).toHaveCount(0)
  await expect(summary.getByRole('alert')).toHaveCount(0)
})

for (const [status, failureCode, stage, reason, feature = 'background-assistance'] of [
  ['FAILED', 'execution_timeout', 'MODEL', '任务已达到「后台执行超时」设置的时限。'],
  ['FAILED', 'execution_timeout', null, '任务已达到「交互执行超时」设置的时限。', 'development-assistant'],
  ['CANCELLED', 'forbidden', 'PREPARE', '本次操作未通过权限检查。'],
  ['CANCELLED', 'cancelled', null, '用户主动取消'],
  ['CANCELLED', null, null, '未记录取消原因'],
  ['INTERRUPTED', 'interrupted', null, '执行节点已中断，任务未能完成。'],
  ['INTERRUPTED', 'outcome_unknown', 'WRITE', '写入结果尚未确认，请先核实数据再决定是否重试。']
]) {
  test(`调用记录按来源显示原因（${feature} / ${status} / ${failureCode}）`, async ({ page }) => {
    state.auditSummary = {
      ...auditSummary,
      feature,
      taskId: '8001',
      attemptId: '8101',
      status,
      failureCode,
      taskDiagnostics: stage ? { stage } : null
    }
    await page.goto('/?view=ai-menu&access=records')
    const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
    await expect(row).toContainText(reason)
    await row.getByRole('button', { name: '查看详情' }).click()
    const summary = page.getByRole('region', { name: '执行摘要', exact: true })
    await expect(summary).toContainText(reason)
    if (failureCode) await expect(summary.getByText(failureCode, { exact: true })).toBeVisible()
    else await expect(summary.getByText('安全错误码', { exact: true })).toHaveCount(0)
  })
}

test('批量任务列出失败表及各表的阶段和原因', async ({ page }) => {
  state.auditSummary = {
    ...auditSummary,
    feature: 'background-assistance',
    taskId: '8001',
    attemptId: '8101',
    status: 'PARTIAL',
    failureCode: 'invalid',
    taskDiagnostics: {
      failedItems: [
        {
          item: 'sales',
          errorCode: 'provider_rate_limit',
          stage: 'MODEL',
          httpStatus: 429,
          providerCode: 'rate_limit_exceeded'
        },
        { item: 'returns', errorCode: 'invalid', stage: 'VALIDATE' }
      ]
    }
  }
  await page.goto('/?view=ai-menu&access=records')
  const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  await expect(row).toContainText('部分完成')
  await expect(row).toContainText('2 张表处理失败')
  await expect(row).toContainText('首张失败表 sales：模型服务限流')
  await row.getByRole('button', { name: '查看详情' }).click()
  const summary = page.getByRole('region', { name: '执行摘要', exact: true })
  await expect(summary.getByRole('heading', { name: '2 张表处理失败' })).toBeVisible()
  const sales = summary.getByRole('listitem').filter({ hasText: 'sales' })
  await expect(sales).toContainText('模型服务限流')
  await expect(sales).toContainText('模型调用')
  await expect(sales).toContainText('429')
  await expect(sales).toContainText('rate_limit_exceeded')
  const returns = summary.getByRole('listitem').filter({ hasText: 'returns' })
  await expect(returns).toContainText('业务校验未通过')
  await expect(returns).toContainText('结果校验')
  await expect(returns).not.toContainText('供应商错误码')
})

test('部分完成时保留执行超时和此前的单表校验失败原因', async ({ page }) => {
  const reason = '任务已达到「后台执行超时」设置的时限。'
  state.auditSummary = {
    ...auditSummary,
    feature: 'background-assistance',
    taskId: '8001',
    attemptId: '8101',
    status: 'PARTIAL',
    failureCode: 'execution_timeout',
    taskDiagnostics: {
      stage: 'MODEL',
      failedItems: [{ item: 'sales', errorCode: 'invalid', stage: 'VALIDATE' }]
    }
  }
  await page.goto('/?view=ai-menu&access=records')
  const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  await expect(row).toContainText(reason)
  await expect(row).toContainText('1 张表处理失败')
  await expect(row).toContainText('首张失败表 sales：业务校验未通过')
  await row.getByRole('button', { name: '查看详情' }).click()
  const summary = page.getByRole('region', { name: '执行摘要', exact: true })
  await expect(summary.getByRole('alert')).toContainText(reason)
  await expect(summary.getByText('execution_timeout', { exact: true })).toBeVisible()
  await expect(summary.getByText('模型调用', { exact: true })).toBeVisible()
  const item = summary.getByRole('listitem').filter({ hasText: 'sales' })
  await expect(item).toContainText('业务校验未通过')
  await expect(item).toContainText('结果校验')
})

test('自动重试成功后保留成功结果和重试步骤', async ({ page }) => {
  state.auditEntries = [
    { ...auditEntry, status: 'FAILED', errorCode: 'provider_unavailable' },
    { ...auditEntry, id: '7003', sequence: 2, previousEntryId: auditEntry.id }
  ]
  await page.goto('/?view=ai-menu&access=records')
  const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  await expect(row).toContainText('已完成')
  await expect(row).not.toContainText('失败')
  await row.getByRole('button', { name: '查看详情' }).click()
  const summary = page.getByRole('region', { name: '执行摘要', exact: true })
  await expect(summary.getByRole('alert')).toHaveCount(0)
  const steps = page.getByRole('navigation', { name: '调用步骤' })
  await expect(steps.getByRole('button', { name: /模型请求.*失败/ })).toBeVisible()
  await expect(steps.getByRole('button', { name: /模型请求.*成功.*自动重试/ })).toBeVisible()
})

test('成功返回的工具调用未通过校验时在步骤和详情中标记校验结果', async ({ page }) => {
  state.auditSummary = { ...auditSummary, status: 'FAILED', failureCode: null }
  state.auditEntries = [
    auditEntry,
    { ...auditToolEntry, toolName: 'propose_sql', validationFailed: true }
  ]
  const message = '建议引用的命名空间不在当前数据源的核对范围内。'
  state.auditToolEvidence = {
    requestBody: JSON.stringify({ name: 'propose_sql', arguments: { sql: 'SELECT 1' } }),
    responseBody: JSON.stringify({ status: 'INVALID', code: 'namespace', message }),
    usageJson: null
  }
  await page.goto('/?view=ai-menu&access=records')
  const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  await row.getByRole('button', { name: '查看详情', exact: true }).click()
  const drawer = page.getByRole('dialog', { name: '调用详情' })
  await expect(drawer.getByRole('alert')).toContainText('这次执行未记录具体失败原因。')
  const steps = drawer.getByRole('navigation', { name: '调用步骤' })
  await expect(steps.getByRole('button', { name: /模型请求.*成功/ })).toBeVisible()
  await expect(drawer.getByRole('tab', { name: '请求', exact: true })).toHaveAttribute(
    'aria-selected',
    'true'
  )
  await steps.getByRole('button', { name: /工具调用.*校验未通过.*propose_sql/ }).click()
  const evidenceHeader = drawer.locator('.ai-audit-evidence-head')
  await expect(evidenceHeader.getByRole('heading', { name: '工具调用 · propose_sql' })).toBeVisible()
  await expect(evidenceHeader.getByText('校验未通过', { exact: true })).toBeVisible()
  await expect(evidenceHeader.getByText('成功', { exact: true })).toHaveCount(0)
  await expect(drawer.getByRole('tab', { name: '响应', exact: true })).toHaveAttribute(
    'aria-selected',
    'true'
  )
  const response = drawer.getByRole('region', { name: '可读', exact: true })
  await expect(response.getByText('INVALID', { exact: true })).toBeVisible()
  await expect(response.getByText('namespace', { exact: true })).toBeVisible()
  await expect(response.getByText(message, { exact: true })).toBeVisible()
})

test('调用记录列表和详情标明多模型执行及总用量', async ({ page }) => {
  state.auditSummary = {
    ...auditSummary,
    modelCount: 2,
    tokenUsage: { ...auditSummary.tokenUsage, modelRequests: 2, reportedRequests: 2 }
  }
  state.auditEntries = [
    auditEntry,
    { ...auditEntry, id: '7003', sequence: 2, modelId: '1002', modelIdentifier: 'next-model' }
  ]
  await page.goto('/?view=ai-menu&access=records')
  const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  const models = '2 个模型（首个为 general-chat）'
  await expect(row).toContainText(models)
  await expect(row).toContainText('总 Token 42（完整）')
  await row.getByRole('button', { name: '查看详情', exact: true }).click()
  const drawer = page.getByRole('dialog', { name: '调用详情' })
  await expect(drawer).toContainText(models)
  await expect(drawer).toContainText('总 Token 42（完整）')
})

test('调用记录单步骤保留左栏，表关联请求直接展示提示和表字段', async ({ page }) => {
  state.auditSummary = { ...auditSummary, feature: 'datasource-relations' }
  state.auditRequest = {
    model: auditSummary.modelIdentifier,
    temperature: 0.7,
    messages: [
      {
        role: 'system',
        content: '# 推断表关联\n\n' + '根据表和字段匹配。\n\n'.repeat(80) + '最后一条说明'
      },
      { role: 'user', content: JSON.stringify(auditTables) }
    ]
  }
  await page.goto('/?view=ai-menu&access=records')
  const row = page.getByRole('row').filter({ hasText: '表关联助手' })
  await row.getByRole('button', { name: '查看详情', exact: true }).click()
  const drawer = page.getByRole('dialog', { name: '调用详情' })
  const navigation = drawer.getByRole('navigation', { name: '调用步骤' })
  await expect(navigation.getByRole('button', { name: /模型请求/ })).toHaveAttribute(
    'aria-pressed',
    'true'
  )
  const evidence = drawer.locator('.ai-audit-step-evidence')
  const readable = evidence.getByRole('region', { name: '可读', exact: true })
  await expect(evidence.getByRole('region', { name: '对话', exact: true })).toHaveCount(0)
  await expect(readable.getByText('推断表关联', { exact: true })).toBeVisible()
  await expect(readable.getByText('system', { exact: true })).toBeVisible()
  await expect(readable.getByText('user', { exact: true })).toBeVisible()
  const table = readable.getByText('synthetic_orders', { exact: true })
  const field = readable.getByRole('rowheader', { name: 'order_id', exact: true })
  await expect(table).toBeInViewport()
  await expect(field).toBeVisible()
  await expect(readable.getByRole('cell', { name: 'BIGINT', exact: true })).toBeVisible()

  await expect(async () => {
    const [rail, title, tab, content] = await Promise.all(
      [
        navigation,
        evidence.getByRole('heading', { name: /模型请求/, level: 3 }),
        evidence.getByRole('tab', { name: '请求', exact: true }),
        readable
      ].map(locator => locator.boundingBox())
    )
    expect(rail.x + rail.width).toBeLessThanOrEqual(title.x)
    expect(Math.abs(tab.x - title.x)).toBeLessThan(2)
    expect(Math.abs(content.x - title.x)).toBeLessThan(2)
  }).toPass({ timeout: 3000 })

  await table.click()
  await expect(field).toBeHidden()
  const temperature = readable.getByText('temperature', { exact: true })
  await expect(temperature).toBeHidden()
  await readable.getByText('模型参数', { exact: true }).click()
  await expect(temperature).toBeVisible()
  await table.click()
  await expect(field).toBeVisible()
  const expand = readable.getByRole('button', { name: '展开全文' })
  await expect(expand).toHaveAttribute('aria-expanded', 'false')
  await expand.click()
  await expect(readable.getByText('最后一条说明', { exact: true })).toBeVisible()

  // Keep the pointer over the expanded prompt. Clicking the last row would scroll it into view.
  const lastValue = readable.getByText('0.7', { exact: true })
  await expect(lastValue).not.toBeInViewport()
  await page.mouse.wheel(0, 10000)
  await expect(lastValue).toBeInViewport({ ratio: 1 })
  const footer = await drawer.locator('.ed-drawer__footer').boundingBox()
  const bottom = await lastValue.evaluate((element) => {
    const rect = element.getBoundingClientRect()
    const hit = document.elementFromPoint(rect.left + rect.width / 2, rect.bottom - 1)
    return { y: rect.bottom, unobstructed: element.contains(hit) }
  })
  expect(bottom.y).toBeLessThanOrEqual(footer.y)
  expect(bottom.unobstructed).toBe(true)

  await readable.getByRole('button', { name: '收起' }).click()
  await expect(expand).toHaveAttribute('aria-expanded', 'false')
})

test('调用记录多步骤在左侧切换并仅加载选中步骤的证据', async ({ page }) => {
  state.auditEntries = [auditEntry, auditToolEntry]
  state.auditResponse = JSON.stringify({
    choices: [0, 1].map(index => ({ index, message: { role: 'assistant', content: auditAnswer } }))
  })
  await page.goto('/?view=ai-menu&access=records')
  const row = page.getByRole('row').filter({ hasText: auditSummary.actorName })
  await row.getByRole('button', { name: '查看详情', exact: true }).click()
  const drawer = page.getByRole('dialog', { name: '调用详情' })
  const navigation = drawer.getByRole('navigation', { name: '调用步骤' })
  const modelStep = navigation.getByRole('button', { name: /模型请求/ })
  const toolStep = navigation.getByRole('button', { name: /search_registered_tables/ })
  const conversation = drawer.getByRole('region', { name: '对话', exact: true })
  await expect(modelStep).toHaveAttribute('aria-pressed', 'true')
  await expect(conversation.getByText(auditQuestion, { exact: true })).toBeVisible()
  const navigationBox = await navigation.boundingBox()
  const conversationBox = await conversation.boundingBox()
  expect(navigationBox.x + navigationBox.width).toBeLessThanOrEqual(conversationBox.x)
  const entryRequests = () =>
    requests.filter(r => r.path.startsWith(`${auditExecutionPath}/entries/`)).map(r => r.path)
  expect(entryRequests()).toEqual([`${auditExecutionPath}/entries/${auditEntry.id}`])

  await drawer.getByRole('tab', { name: '响应', exact: true }).click()
  await expect(conversation.getByText(auditAnswer, { exact: true })).toBeVisible()
  const readable = drawer.getByRole('region', { name: '可读', exact: true })
  await expect(readable.getByText(auditAnswer, { exact: true })).toBeVisible()

  await toolStep.click()
  await expect(toolStep).toHaveAttribute('aria-pressed', 'true')
  await expect(modelStep).toHaveAttribute('aria-pressed', 'false')
  await expect(conversation).toHaveCount(0)
  await expect(readable.getByText('synthetic orders lookup', { exact: true })).toBeVisible()
  await drawer.getByRole('tab', { name: '响应', exact: true }).click()
  await expect(readable).toContainText(auditToolResponse)
  await drawer.getByRole('radiogroup', { name: '正文视图' }).getByText('JSON', { exact: true }).click()
  await expect(drawer.locator('pre.ai-audit-body')).toHaveJSProperty('textContent', auditToolResponse)
  await drawer.getByRole('tab', { name: '技术详情', exact: true }).click()
  await expect(drawer.getByText(auditToolEntry.id, { exact: true })).toBeVisible()
  await expect(drawer.getByText('未知', { exact: true })).toHaveCount(0)
  expect(entryRequests()).toEqual([
    `${auditExecutionPath}/entries/${auditEntry.id}`,
    `${auditExecutionPath}/entries/${auditToolEntry.id}`
  ])
})

test('发现不要求名称，不自动选择；手动模式及改名免测、连接变更撤销资格', async ({ page }) => {
  const dialog = await openNew(page)
  await dialog.getByRole('button', { name: '测试并刷新模型', exact: true }).click()
  await expect.poll(() => requests.filter((r) => r.path === '/ai/models/discover').length).toBe(1)
  await expect(dialog.getByRole('status')).toHaveText('已加载 2 个模型')
  await expect(dialog.getByRole('status')).toHaveClass(/ai-passed/)
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
  await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
  await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
  await dialog.getByRole('button', { name: '测试模型', exact: true }).click()
  await expect(dialog.getByRole('status').filter({ hasText: '测试通过' })).toHaveAttribute(
    'title',
    '基础生成和结构化响应均通过。'
  )
  await expect(dialog.getByText('基础生成：测试通过', { exact: false })).toHaveCount(0)
  await dialog.getByPlaceholder('例如：通用分析模型').fill('新的模型')
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeEnabled()
  await dialog.getByPlaceholder('请输入 API Key').fill('changed-synthetic-key')
  await expect(dialog.getByPlaceholder('请输入模型标识')).toHaveValue('')
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
})

test('编辑留空密钥，改名直接保存；请求不带旧密钥', async ({ page }) => {
  await page
    .getByRole('row')
    .filter({ hasText: '通用模型' })
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByPlaceholder('留空保留原密钥')).toHaveValue('')
  await dialog.getByPlaceholder('留空保留原密钥').focus()
  await dialog.getByPlaceholder('留空保留原密钥').blur()
  await expect(dialog.getByText('请输入 API Key', { exact: true })).toHaveCount(0)
  await dialog.getByPlaceholder('例如：通用分析模型').fill('通用模型改名')
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  const save = requests.find((r) => r.method === 'POST' && r.path === '/ai/models/1001')
  expect(save.body.apiKey).toBe('')
  expect(save.body.testProof).toBeUndefined()
  expect(save.body.expectedVersion).toBe(0)
})

test('编辑模型查看已保存密钥需要验证，且不会修改表单', async ({ page }) => {
  await page
    .getByRole('row')
    .filter({ hasText: '通用模型' })
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  const editor = page.getByRole('dialog', { name: '编辑模型' })
  const key = editor.getByPlaceholder('留空保留原密钥')
  await expect(editor.getByRole('button', { name: '查看已保存值' })).toHaveCount(0)
  await key.locator('..').locator('.ed-input__password').click()
  const reveal = page.getByRole('dialog', { name: '查看模型 API Key' })
  await expect(
    reveal.getByText('请输入当前用户的密码，验证后可查看此模型已保存的 API Key。')
  ).toBeVisible()
  await reveal.getByLabel('当前用户密码').fill('incorrect')
  await reveal.getByRole('button', { name: '验证并查看' }).click()
  await expect(reveal.getByText(/无法查看/)).toBeVisible()
  await expect(reveal.getByText('saved-synthetic-key')).toHaveCount(0)
  await reveal.getByLabel('当前用户密码').fill('synthetic-password')
  await reveal.getByRole('button', { name: '验证并查看' }).click()
  await expect(reveal.getByText('saved-synthetic-key')).toBeVisible()
  expect(requests.filter((r) => r.path === '/sensitive/reveal').at(-1).body).toMatchObject({
    resourceId: '1001',
    secretType: 'AI_MODEL_API_KEY'
  })
  await reveal.getByRole('button', { name: '关闭' }).click()
  await expect(key).toHaveValue('')
  await key.locator('..').locator('.ed-input__password').click()
  await expect(reveal.getByText('saved-synthetic-key')).toHaveCount(0)
  await expect(reveal.getByLabel('当前用户密码')).toHaveValue('')
  await reveal.getByRole('button', { name: '关闭' }).click()
  await editor.getByPlaceholder('例如：通用分析模型').fill('更名')
  await editor.getByRole('button', { name: '保存', exact: true }).click()
  expect(requests.find((r) => r.method === 'POST' && r.path === '/ai/models/1001').body.apiKey).toBe(
    ''
  )
})

test('编辑模型时新输入的六颗星按本地密钥显隐', async ({ page }) => {
  await page
    .getByRole('row')
    .filter({ hasText: '通用模型' })
    .getByRole('button', { name: '编辑', exact: true })
    .click()
  const editor = page.getByRole('dialog', { name: '编辑模型' })
  const key = editor.getByPlaceholder('留空保留原密钥')
  await key.fill('******')
  await key.locator('..').locator('.ed-input__password').click()
  await expect(key).toHaveAttribute('type', 'text')
  await expect(page.getByRole('dialog', { name: '查看模型 API Key' })).toHaveCount(0)
})

test('手动模型标识必填提示使用本地化文案', async ({ page }) => {
  const dialog = await openNew(page)
  await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
  const identifier = dialog.getByPlaceholder('请输入模型标识')
  await identifier.fill('example')
  await identifier.clear()
  await identifier.blur()
  await expect(dialog.locator('.ai-identifier-field .ed-form-item__error')).toHaveText(
    '请输入模型标识'
  )
  await expect(dialog.locator('.ai-identifier-field .ed-form-item__error')).toHaveCSS(
    'font-size',
    '12px'
  )
  await expect(dialog.locator('.ai-identifier-field .ed-form-item__error')).toHaveCSS(
    'line-height',
    '14px'
  )
  await identifier.fill('   ')
  await identifier.blur()
  await expect(dialog.locator('.ai-identifier-field .ed-form-item__error')).toHaveText(
    '请输入模型标识'
  )
  await identifier.fill('example')
  await identifier.blur()
  await expect(dialog.locator('.ai-identifier-field .ed-form-item__error')).toHaveCount(0)
})

test('模型必填字段使用本地化校验提示和 12px 字号', async ({ page }) => {
  const dialog = await openNew(page)
  for (const [placeholder, message] of [
    ['例如：通用分析模型', '请输入模型名称'],
    ['https://api.example.com/v1', '请输入接口地址'],
    ['请输入 API Key', '请输入 API Key']
  ]) {
    const input = dialog.getByPlaceholder(placeholder)
    await input.fill(' ')
    await input.clear()
    await input.blur()
    const error = input.locator('xpath=ancestor::div[contains(@class,"ed-form-item")]').locator(
      '.ed-form-item__error'
    )
    await expect(error).toHaveText(message)
    await expect(error).toHaveCSS('font-size', '12px')
    await expect(error).toHaveCSS('line-height', '14px')
    await input.fill(placeholder === 'https://api.example.com/v1' ? 'https://mock.invalid/v1' : 'test')
    await input.blur()
    await expect(error).toHaveCount(0)
  }
})

test('同连接刷新失败保留列表，过期测试响应不能恢复资格', async ({ page }) => {
  const dialog = await openNew(page)
  await dialog.getByRole('button', { name: '测试并刷新模型', exact: true }).click()
  await expect.poll(() => requests.filter((r) => r.path === '/ai/models/discover').length).toBe(1)
  await page.route('**/fixture-api/ai/models/discover', (r) => r.fulfill({ status: 503, json: {} }))
  await dialog.getByRole('button', { name: '测试并刷新模型', exact: true }).click()
  await expect(dialog.getByRole('status')).toContainText('获取模型列表失败')
  await expect(dialog.getByRole('status')).toHaveClass(/ai-failed/)
  await dialog.locator('.ed-select').nth(1).click()
  await expect(page.getByRole('option', { name: 'general-chat', exact: true })).toBeVisible()
  await page.getByRole('option', { name: 'general-chat', exact: true }).click()
  await page.route('**/fixture-api/ai/models/test', async (r) => {
    await new Promise((resolve) => setTimeout(resolve, 250))
    await r.fulfill({ json: { basic: true, structured: true, testProof: 'late-proof' } })
  })
  await dialog.getByRole('button', { name: '测试模型', exact: true }).click()
  await dialog.getByPlaceholder('https://api.example.com/v1').fill('https://changed.invalid/v1')
  await page.waitForTimeout(350)
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
  await expect(dialog.getByText('测试通过', { exact: true })).toHaveCount(0)
})

for (const [code, message] of [
  ['dns_failed', '无法解析模型服务域名'],
  ['connection_failed', '无法连接模型服务'],
  ['tls_failed', '模型服务 TLS 握手或证书校验失败']
])
  test(`模型连接错误显示具体原因并保留内网地址和输入 ${code}`, async ({ page }) => {
    const dialog = await openNew(page)
    await dialog
      .getByPlaceholder('https://api.example.com/v1')
      .fill('http://models.internal:11434/gateway/v1')
    await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
    await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
    await page.route('**/fixture-api/ai/models/test', (route) =>
      route.fulfill({ json: { basic: false, structured: false, errorCode: code, testProof: null } })
    )
    await dialog.getByRole('button', { name: '测试模型', exact: true }).click()
    await expect(dialog.getByRole('alert')).toContainText(message)
    await expect(dialog.getByRole('status')).toHaveText('测试失败')
    await expect(dialog.getByRole('status')).toHaveClass(/ai-failed/)
    await expect(
      dialog.getByText(/基础生成：测试失败\s*·\s*结构化响应：测试失败/)
    ).toBeVisible()
    await expect(dialog.getByRole('button', { name: '重新测试', exact: true })).toBeEnabled()
    await expect(dialog.getByPlaceholder('https://api.example.com/v1')).toHaveValue(
      'http://models.internal:11434/gateway/v1'
    )
    await expect(dialog.getByPlaceholder('请输入模型标识')).toHaveValue('manual-model')
    await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
  })

test('刷新空列表提示手动输入；成功提示在连接改变后清除', async ({ page }) => {
  const dialog = await openNew(page)
  await page.route('**/fixture-api/ai/models/discover', (route) => route.fulfill({ json: [] }))
  await dialog.getByRole('button', { name: '测试并刷新模型', exact: true }).click()
  await expect(dialog.getByRole('status')).toHaveText('暂无模型，请手动输入。')
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
  await page.unroute('**/fixture-api/ai/models/discover')
  await dialog.getByRole('button', { name: '测试并刷新模型', exact: true }).click()
  await expect(dialog.getByRole('status')).toHaveText('已加载 2 个模型')
  await dialog.getByPlaceholder('https://api.example.com/v1').fill('https://changed.invalid/v1')
  await expect(dialog.getByRole('status')).toHaveCount(0)
})

test('模型列表测试成功与失败均有消息反馈', async ({ page }) => {
  const row = page.getByRole('row').filter({ hasText: '通用模型' })
  await row.getByRole('button', { name: '测试', exact: true }).click()
  await expect(page.locator('.ed-message--success')).toContainText('“通用模型”测试通过')
  await page.route('**/fixture-api/ai/models/1001/test', (route) =>
    route.fulfill({
      json: {
        basic: false,
        structured: false,
        errorCode: 'provider_authentication',
        testProof: null
      }
    })
  )
  await row.getByRole('button', { name: '测试', exact: true }).click()
  await expect(page.locator('.ed-message--error')).toContainText('模型服务认证失败')
})

test('模型测试图标随按钮颜色变化，包括暗色和测试中禁用状态', async ({ page }) => {
  const row = page.getByRole('row').filter({ hasText: '通用模型' })
  const button = row.getByRole('button', { name: '测试', exact: true })
  const iconMatchesButton = () =>
    button.evaluate((element) => {
      const color = getComputedStyle(element).color
      return [...element.querySelectorAll('svg path')].every(
        (path) => getComputedStyle(path).fill === color
      )
    })
  await expect.poll(iconMatchesButton).toBe(true)
  await button.hover()
  await expect.poll(iconMatchesButton).toBe(true)
  await page.evaluate(() => document.documentElement.classList.add('dark'))
  await expect.poll(iconMatchesButton).toBe(true)
  await page.route('**/fixture-api/ai/models/1001/test', async (route) => {
    await new Promise((resolve) => setTimeout(resolve, 600))
    await route.fulfill({ json: { basic: true, structured: true } })
  })
  await button.click()
  await expect(button).toBeDisabled()
  await expect.poll(iconMatchesButton).toBe(true)
  await expect(button).toBeEnabled()
})

test('放弃修改二次确认及切换身份清除编辑状态', async ({ page }) => {
  const dialog = await openNew(page)
  await dialog.getByRole('button', { name: '取消', exact: true }).click()
  await expect(page.getByRole('dialog', { name: '放弃未保存的修改？' })).toBeVisible()
  await page.getByRole('button', { name: '继续编辑', exact: true }).click()
  await expect(dialog.getByPlaceholder('请输入 API Key')).toHaveValue('synthetic-not-a-secret')
  await page.evaluate(() => window.aiSwitchUser())
  await expect(page.getByPlaceholder('请输入 API Key')).toHaveCount(0)
})

test('组织搜索保留隐藏选择，批量初始未选策略且仅提交明确ID', async ({ page }) => {
  await page.getByRole('tab', { name: '使用设置', exact: true }).click()
  await expect(page.locator('.ai-usage h2').first()).toHaveCSS('font-weight', '500')
  await page
    .getByRole('checkbox', { name: '选择销售部', exact: true })
    .locator('xpath=ancestor::label')
    .click()
  await page.getByRole('textbox', { name: '搜索组织名称', exact: true }).fill('财务')
  await expect(page.getByText('其中 1 个不在当前搜索结果中')).toBeVisible()
  await page
    .getByRole('checkbox', { name: '选择财务部', exact: true })
    .locator('xpath=ancestor::label')
    .click()
  await page.getByRole('button', { name: '批量配置', exact: true }).click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.getByRole('button', { name: '应用到 2 个组织' })).toBeDisabled()
  await expect(dialog.locator('.ai-batch-scope')).toContainText('当前策略不一致')
  await dialog.getByRole('button', { name: '查看名单', exact: true }).click()
  await expect(dialog.locator('.ai-selected-list li')).toHaveText([
    '销售部继承系统默认',
    '财务部指定模型 · 财务内网模型'
  ])
  await dialog.screenshot({ path: 'output/ai-org-batch.png' })
  await dialog
    .getByRole('radio', { name: '继承系统默认', exact: true })
    .locator('xpath=ancestor::label')
    .click()
  await dialog.getByRole('button', { name: '应用到 2 个组织' }).click()
  const batch = requests.find((r) => r.path === '/ai/org-policies/batch')
  expect(batch.body.organizations.map((o) => o.id).sort()).toEqual(['21', '22'])
  expect(batch.body.modelId).toBeNull()
})

test('空名称子组织保留名称行，父组织名与正常子组织对齐且配置保持独立 ID', async ({ page }) => {
  state.orgs = [
    { ...state.orgs[0], id: '31', name: '', parentName: 'BBChiCken' },
    { ...state.orgs[1], id: '32', name: 'ChiCkenmMachine', parentName: 'BBChiCken' },
    { ...state.orgs[0], id: '33', name: 'BBChiCken', parentName: '' },
    { ...state.orgs[0], id: '34', name: 'ChiCkenmMachine', parentName: '另一父组织' }
  ]
  await page.getByRole('tab', { name: '使用设置', exact: true }).click()
  const rows = page.locator('.ai-org-table .ed-table__body-wrapper tbody tr')
  await expect(rows).toHaveCount(4)
  const checkLayout = async () => {
    const cells = rows.locator('td:nth-child(2)')
    const offsets = await cells.evaluateAll(elements =>
      elements.slice(0, 2).map(cell => {
        const parent = cell.querySelector('.ai-secondary').getBoundingClientRect()
        const name = cell.querySelector('strong').getBoundingClientRect()
        return {
          nameHeight: name.height,
          parentOffset: parent.top - cell.getBoundingClientRect().top
        }
      })
    )
    expect(offsets[0].nameHeight).toBeGreaterThanOrEqual(22)
    expect(offsets[0].parentOffset).toBeCloseTo(offsets[1].parentOffset, 0)
  }
  await checkLayout()
  await expect(rows.nth(0)).toContainText('继承系统默认')
  await expect(rows.nth(1)).toContainText('指定模型')
  const search = page.getByRole('textbox', { name: '搜索组织名称', exact: true })
  await search.fill('ChiCkenmMachine')
  await expect(rows).toHaveCount(2)
  await expect(rows.nth(0)).toContainText('BBChiCken')
  await expect(rows.nth(1)).toContainText('另一父组织')
  await search.fill('')
  await expect(rows).toHaveCount(4)
  await checkLayout()
  await rows.nth(0).getByRole('button', { name: '配置', exact: true }).click()
  const dialog = page.getByRole('dialog')
  await dialog
    .getByRole('radio', { name: '禁用 AI 服务', exact: true })
    .locator('xpath=ancestor::label')
    .click()
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  expect(requests.find(r => r.path === '/ai/org-policies/batch').body.organizations).toEqual([
    { id: '31', expectedVersion: null }
  ])
  await expect(rows).toHaveCount(4)
  await checkLayout()
})

test('单组织配置对齐原型：策略卡片、生效模型、禁用说明和规则展开', async ({ page }) => {
  await page.addStyleTag({ content: productRadioRule })
  await page.getByRole('tab', { name: '使用设置', exact: true }).click()
  const configure = page
    .getByRole('row')
    .filter({ hasText: '销售部' })
    .getByRole('button', { name: '配置', exact: true })
  await expect(configure).toHaveClass(/is-text/)
  await expect(configure.locator('svg')).toBeVisible()
  await configure.click()
  const dialog = page.getByRole('dialog')
  await expect(dialog.locator('.ai-org-form .ed-form-item.is-required').first()).toHaveClass(
    /asterisk-right/
  )
  expect(Math.round((await dialog.boundingBox()).width)).toBe(600)
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
  await expect(dialog.locator('.ai-org-identity')).toContainText('上级组织：总部')
  await expect(dialog.locator('.ai-policy-preview')).toHaveText('生效模型通用模型')
  for (const card of await dialog.locator('.ai-policy-options .ed-radio').all()) {
    const bounds = await card.boundingBox()
    expect(Math.round(bounds.height)).toBe(52)
    expect(Math.round(bounds.width)).toBe(552)
  }
  await dialog.screenshot({ path: 'output/ai-org-single.png' })
  await dialog.locator('summary').click()
  await expect(dialog.locator('.ai-rules li')).toHaveCount(3)
  await expect(dialog.locator('.ai-rules')).toContainText(
    '组织代理按目标组织，后台任务按保存的执行身份。'
  )
  await dialog
    .getByRole('radio', { name: '指定模型', exact: true })
    .locator('xpath=ancestor::label')
    .click()
  await expect(dialog.locator('.ai-policy-preview')).toHaveCount(0)
  await dialog.locator('.ed-select').click()
  await page.getByRole('option', { name: '财务内网模型', exact: true }).click()
  await expect(dialog.locator('.ai-policy-preview')).toContainText('财务内网模型')
  await dialog
    .getByRole('radio', { name: '禁用 AI 服务', exact: true })
    .locator('xpath=ancestor::label')
    .click()
  await expect(dialog.locator('.ai-policy-notice')).toHaveText(
    '保存后，该组织的成员、代理及后台任务将停止新的 AI 调用。'
  )
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeEnabled()
  await dialog.getByRole('button', { name: '取消', exact: true }).click()
  const confirmation = page.getByRole('dialog', { name: '放弃未保存的修改？' })
  await expect(confirmation.locator('.ed-message-box__status')).toHaveCount(1)
  await confirmation.getByRole('button', { name: '继续编辑', exact: true }).click()
  await expect(dialog.locator('.ai-policy-notice')).toBeVisible()
})

for (const viewport of [
  { width: 1600, height: 1000 },
  { width: 1280, height: 720 }
])
  test(`原型布局与设置抽屉 ${viewport.width}`, async ({ page }) => {
    await page.setViewportSize(viewport)
    await expect(page.getByRole('columnheader')).toHaveCount(6)
    // 窄窗口下横向滚动表格，操作按钮仍固定可见且完整落在单元格内。
    await page.setViewportSize({ width: 900, height: viewport.height })
    const actions = page.locator('.ai-row-actions').first()
    for (const name of ['编辑', '测试', '更多']) {
      const button = actions.getByRole('button', { name, exact: true })
      await expect(button).toHaveClass(/is-text/)
      await expect(button.locator('svg')).toBeVisible()
    }
    await expect
      .poll(() =>
        actions.locator('button').evaluateAll((buttons) =>
          buttons.slice(1).map((button, index) =>
            Math.round(button.getBoundingClientRect().left - buttons[index].getBoundingClientRect().right)
          )
        )
      )
      .toEqual([4, 4])
    const before = await actions.boundingBox()
    await page.locator('.ai-model-table .ed-scrollbar__wrap').evaluate((element) => {
      element.scrollLeft = element.scrollWidth
    })
    await expect.poll(async () => (await actions.boundingBox()).x).toBeCloseTo(before.x, 0)
    expect(
      await actions.locator('button').evaluateAll((buttons) =>
        buttons.every((button) => {
          const bounds = button.getBoundingClientRect()
          const cell = button.closest('td').getBoundingClientRect()
          return (
            bounds.left >= cell.left && bounds.right <= cell.right && bounds.right <= innerWidth
          )
        })
      )
    ).toBe(true)
    await page.setViewportSize(viewport)
    await page.getByRole('tab', { name: '使用设置', exact: true }).click()
    await page.getByRole('button', { name: '调用限制', exact: true }).click()
    const dialog = page.getByRole('dialog')
    await expect(dialog.getByRole('tab')).toHaveText([
      '执行限制',
      '并发与排队',
      '自动重试',
      '数据留存'
    ])
    await dialog.getByRole('tab', { name: '并发与排队' }).click()
    await expect(dialog.getByRole('textbox', { name: '后台任务并发上限' })).toBeVisible()
    await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeInViewport()
    expect(await page.evaluate(() => document.documentElement.scrollWidth <= innerWidth)).toBe(true)
    await page.screenshot({ path: `output/ai-limits-${viewport.width}.png` })
  })

test('调用限制抽屉滚动到底后最后一项不被操作栏遮挡', async ({ page }) => {
  await page.getByRole('tab', { name: '使用设置', exact: true }).click()
  await page.getByRole('button', { name: '调用限制', exact: true }).click()
  const dialog = page.getByRole('dialog')
  const body = dialog.locator('.ed-tabs__content')
  const footer = dialog.locator('.ed-drawer__footer')
  const lastField = dialog.getByRole('textbox', { name: '最大输出长度' })
  for (const viewport of [
    { width: 1600, height: 1000 },
    { width: 1280, height: 720 },
    { width: 900, height: 600 },
    { width: 390, height: 650 }
  ]) {
    await page.setViewportSize(viewport)
    await body.hover()
    await page.mouse.wheel(0, 10000)
    await expect
      .poll(() =>
        body.evaluate((element) => element.scrollHeight - element.clientHeight - element.scrollTop)
      )
      .toBeLessThan(2)
    const bodyBox = await body.boundingBox()
    const footerBox = await footer.boundingBox()
    const fieldBox = await lastField.boundingBox()
    expect(bodyBox.y + bodyBox.height).toBeLessThanOrEqual(footerBox.y)
    expect(fieldBox.y + fieldBox.height).toBeLessThanOrEqual(footerBox.y)
    await expect(lastField).toBeInViewport()
    await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeInViewport()
  }
  await dialog.getByRole('tab', { name: '数据留存' }).click()
  await dialog.getByRole('textbox', { name: '任务结果与待投递通知' }).fill('8')
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  expect(
    requests.find((r) => r.path === '/ai/settings' && r.method === 'POST').body.retention
  ).toMatchObject({ deliveryDays: 8 })
})

test('保存结果未知时按稳定ID核对并保留候选，禁止自动另建', async ({ page }) => {
  const dialog = await openNew(page)
  await dialog.getByPlaceholder('例如：通用分析模型').fill('新的模型')
  await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
  await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
  await dialog.getByRole('button', { name: '测试模型', exact: true }).click()
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeEnabled()
  await page.route('**/fixture-api/ai/models', async (route) => {
    if (route.request().method() !== 'POST') return route.fallback()
    const body = route.request().postDataJSON()
    state.models.push(makeModel(body.id, body.name, { ...body }))
    await route.abort('connectionfailed')
  })
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect
    .poll(() => requests.filter((r) => r.path === '/ai/models/2001' && r.method === 'GET').length)
    .toBe(1)
  await expect(dialog.getByPlaceholder('例如：通用分析模型')).toHaveValue('新的模型')
  expect(requests.filter((r) => r.path === '/ai/models/drafts')).toHaveLength(1)
})

test('维护失败保留表单与手动模型标识，样本默认关闭', async ({ page }) => {
  const dialog = await openNew(page)
  await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
  await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
  await page.route('**/fixture-api/ai/models/test', (route) =>
    route.fulfill({
      json: { basic: true, structured: false, errorCode: 'response_invalid', testProof: null }
    })
  )
  await dialog.getByRole('button', { name: '测试模型', exact: true }).click()
  await expect(dialog.getByRole('alert')).toContainText('模型返回的数据格式异常')
  await expect(dialog.getByPlaceholder('请输入模型标识')).toHaveValue('manual-model')
  await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeDisabled()
  await dialog.getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('button', { name: '放弃修改', exact: true }).click()
  await page.getByRole('tab', { name: '使用设置', exact: true }).click()
  await page.getByRole('button', { name: '数据使用范围', exact: true }).click()
  await expect(
    page.getByRole('dialog').getByRole('switch', { name: '允许发送样本明细' })
  ).not.toBeChecked()
})

for (const mode of ['新增', '编辑'])
  test(`${mode}模型抽屉滚动到底后最终处理位置说明不被遮挡`, async ({ page }) => {
    let dialog
    if (mode === '新增') {
      dialog = await openNew(page)
      await dialog.getByPlaceholder('例如：通用分析模型').fill('新增模型')
      await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
      await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
      await dialog.getByRole('button', { name: '测试模型', exact: true }).click()
      await expect(dialog.getByRole('status', { name: '' })).toHaveText('测试通过')
    } else {
      await page
        .getByRole('row')
        .filter({ hasText: '通用模型' })
        .getByRole('button', { name: '编辑', exact: true })
        .click()
      dialog = page.getByRole('dialog')
      await expect(dialog.getByPlaceholder('留空保留原密钥')).toBeVisible()
    }
    const body = dialog.locator('.ed-drawer__body')
    const footer = dialog.locator('.ed-drawer__footer')
    const note = dialog.getByPlaceholder('选填，不含密钥或连接凭据')
    for (const viewport of [
      { width: 1600, height: 1000 },
      { width: 1280, height: 720 },
      { width: 900, height: 600 }
    ]) {
      await page.setViewportSize(viewport)
      await body.hover()
      await page.mouse.wheel(0, 10000)
      await expect
        .poll(() =>
          body.evaluate((element) => element.scrollHeight - element.clientHeight - element.scrollTop)
        )
        .toBeLessThan(2)
      const bodyBox = await body.boundingBox()
      const footerBox = await footer.boundingBox()
      const noteBox = await note.boundingBox()
      expect(bodyBox.y + bodyBox.height).toBeLessThanOrEqual(footerBox.y)
      expect(noteBox.y + noteBox.height).toBeLessThanOrEqual(footerBox.y)
      await expect(note).toBeInViewport()
      await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeInViewport()
    }
    await note.fill('合成的处理位置说明')
    await dialog.getByRole('button', { name: '保存', exact: true }).click()
    await expect(dialog).not.toBeVisible()
    const path = mode === '新增' ? '/ai/models' : '/ai/models/1001'
    expect(requests.find((r) => r.method === 'POST' && r.path === path).body.processingNote).toBe(
      '合成的处理位置说明'
    )
  })

for (const dark of [false, true])
  test(`模型抽屉视觉检查 ${dark ? 'dark' : 'light'}`, async ({ page }) => {
    await page.setViewportSize({ width: 1280, height: 720 })
    if (dark) await page.evaluate(() => document.documentElement.classList.add('dark'))
    const dialog = await openNew(page)
    await expect(dialog.getByRole('button', { name: '保存', exact: true })).toBeInViewport()
    await expect(dialog.getByRole('button', { name: '测试模型', exact: true })).toBeInViewport()
    await dialog.getByPlaceholder('选填，不含密钥或连接凭据').scrollIntoViewIfNeeded()
    await expect(dialog.getByPlaceholder('选填，不含密钥或连接凭据')).toBeInViewport()
    await page.screenshot({ path: `output/ai-model-${dark ? 'dark' : 'light'}.png` })
  })

test('系统默认模型入口、菜单和变更/清除确认与原型一致', async ({ page }) => {
  const trigger = page.locator('.ai-default-model-select')
  await expect(trigger).toContainText('系统默认模型')
  await expect(trigger).toHaveAttribute('title', '当前：通用模型')
  expect(Math.round((await trigger.boundingBox()).width)).toBe(146)
  await expect(trigger.locator('svg')).toHaveCount(2)
  await trigger.click()
  await expect(page.getByRole('option')).toHaveText(['不设置默认模型', '通用模型', '财务内网模型'])
  expect(
    Math.round(
      (await page.locator('.ai-default-model-options .ed-select-dropdown').boundingBox()).width
    )
  ).toBe(280)
  const originalViewport = page.viewportSize()
  for (const width of [1600, 1280, 900]) {
    await page.setViewportSize({ width, height: 900 })
    await expect
      .poll(async () => {
        const button = await trigger.boundingBox()
        const menu = await page.locator('.ed-popper.ai-default-model-options').boundingBox()
        return (
          menu.y >= button.y + button.height &&
          Math.abs(menu.x + menu.width - button.x - button.width) <= 2
        )
      })
      .toBe(true)
  }
  await page.setViewportSize(originalViewport)
  await page.getByRole('option', { name: '财务内网模型', exact: true }).click()
  let dialog = page.locator('.ai-model-default-confirm')
  await expect(dialog).toContainText('变更系统默认模型？')
  await expect(dialog.locator('.ai-default-content strong')).toHaveText('财务内网模型')
  await expect(dialog).toContainText('2 个继承系统默认的组织（销售部、研发部）')
  await expect(dialog.locator('.ed-message-box__status')).toHaveCount(1)
  await dialog.getByRole('button', { name: '取消', exact: true }).click()
  expect(requests.filter((r) => r.path === '/ai/settings' && r.method === 'POST')).toHaveLength(0)
  await expect(page.locator('.ed-message')).toHaveCount(0)
  await trigger.click()
  await page.getByRole('option', { name: '不设置默认模型', exact: true }).click()
  await expect(dialog.getByRole('button', { name: '清除默认模型', exact: true })).toHaveClass(
    /ed-button--danger/
  )
  await expect(dialog).toContainText('不会自动换用其他模型。')
  await dialog.getByRole('button', { name: '取消', exact: true }).click()
  await trigger.click()
  await page.getByRole('option', { name: '财务内网模型', exact: true }).click()
  await expect(dialog.getByRole('button', { name: '确认变更', exact: true })).toHaveClass(
    /ed-button--primary/
  )
  await dialog.screenshot({ path: 'output/ai-default-confirm.png' })
  await dialog.getByRole('button', { name: '确认变更', exact: true }).click()
  await expect(trigger).toHaveAttribute('title', '当前：财务内网模型')
  await expect(
    page.locator('.ed-message--success').filter({ hasText: '系统默认模型已更新' })
  ).toHaveCount(1)
  await expect(trigger).toContainText('系统默认模型')
  expect(requests.find((r) => r.path === '/ai/settings' && r.method === 'POST').body).toMatchObject(
    { defaultModelId: '1002', impactToken: 'synthetic-impact' }
  )
  await trigger.click()
  await page.getByRole('option', { name: '不设置默认模型', exact: true }).click()
  await dialog.getByRole('button', { name: '清除默认模型', exact: true }).click()
  await expect(
    page.locator('.ed-message--success').filter({ hasText: '已清除系统默认模型' })
  ).toHaveCount(1)
  await expect(trigger).toHaveAttribute('title', '当前：不设置默认模型')
})

test('清除默认模型弹窗使用标准关闭按钮且关闭不提交', async ({ page }) => {
  const trigger = page.locator('.ai-default-model-select')
  await trigger.click()
  await page.getByRole('option', { name: '不设置默认模型', exact: true }).click()
  const dialog = page.locator('.ai-model-default-confirm')
  const close = dialog.locator('.ed-message-box__headerbtn')
  await expect(dialog).toContainText('清除系统默认模型？')
  await expect(close).toBeVisible()
  await close.click()
  await expect(dialog).toHaveCount(0)
  expect(requests.filter((r) => r.path === '/ai/settings' && r.method === 'POST')).toHaveLength(0)
  await expect(trigger).toHaveAttribute('title', '当前：通用模型')
})

for (const [option, message] of [
  ['财务内网模型', '设置系统默认模型失败'],
  ['不设置默认模型', '清除系统默认模型失败']
])
  test(`默认模型影响查询失败有提示且不提交：${option}`, async ({ page }) => {
    await page.route('**/fixture-api/ai/settings/impact**', (route) => route.abort('failed'))
    await page.locator('.ai-default-model-select').click()
    await page.getByRole('option', { name: option, exact: true }).click()
    await expect(page.locator('.ed-message--error')).toContainText(message)
    await expect(page.locator('.ed-message--success')).toHaveCount(0)
    expect(requests.filter((r) => r.path === '/ai/settings' && r.method === 'POST')).toHaveLength(0)
    await expect(page.locator('.ai-default-model-select')).toHaveAttribute(
      'title',
      '当前：通用模型'
    )
  })

test('默认模型提交断网提示结果未确认，不报成功或自动重试', async ({ page }) => {
  let submissions = 0
  await page.route('**/fixture-api/ai/settings', (route) => {
    if (route.request().method() !== 'POST') return route.fallback()
    submissions++
    return route.abort('failed')
  })
  await page.locator('.ai-default-model-select').click()
  await page.getByRole('option', { name: '财务内网模型', exact: true }).click()
  await page.getByRole('button', { name: '确认变更', exact: true }).click()
  await expect(page.locator('.ed-message--error')).toContainText('操作结果未确认')
  await expect(page.locator('.ed-message--success')).toHaveCount(0)
  expect(submissions).toBe(1)
})

test('默认模型已保存但运行策略未生效时只提示待生效', async ({ page }) => {
  await page.route('**/fixture-api/ai/settings', (route) => {
    if (route.request().method() !== 'POST') return route.fallback()
    Object.assign(state.settings, route.request().postDataJSON(), { runtimeState: 'UPDATING' })
    return route.fulfill({ json: state.settings })
  })
  await page.locator('.ai-default-model-select').click()
  await page.getByRole('option', { name: '财务内网模型', exact: true }).click()
  await page.getByRole('button', { name: '确认变更', exact: true }).click()
  await expect(page.locator('.ed-message--warning')).toContainText('运行策略尚未生效')
  await expect(page.locator('.ed-message--success')).toHaveCount(0)
})

test('零模型阻止开启，历史开启仍可关闭', async ({ page }) => {
  state.models = []
  state.settings.defaultModelId = null
  await page.reload()
  const master = page.getByRole('switch', { name: 'AI 服务', exact: true })
  await expect(page.getByText('当前没有模型可供调用。')).toBeVisible()
  await expect(master).toBeChecked()
  await page.locator('.ai-master-switch .ed-switch').click()
  await page.getByRole('button', { name: '关闭服务', exact: true }).click()
  await expect(master).not.toBeChecked()
  await expect(master).toBeDisabled()
  await expect(page.getByText('请先添加模型，再开启 AI 服务。')).toBeVisible()
  const dialog = await openNew(page)
  await dialog.getByPlaceholder('例如：通用分析模型').fill('新模型')
  await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
  await dialog.getByPlaceholder('请输入模型标识').fill('new-model')
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(master).toBeEnabled()
  const search = page.getByPlaceholder('搜索模型名称或标识')
  await search.fill('no-match')
  await search.press('Enter')
  await expect(page.getByText('暂无模型', { exact: true })).toBeVisible()
  await page.locator('.ai-master-switch .ed-switch').click()
  await expect(master).toBeChecked()
})

test('开启被服务端拒绝后重新读取设置和模型状态', async ({ page }) => {
  state.settings.enabled = false
  state.settings.defaultModelId = null
  await page.reload()
  const master = page.getByRole('switch', { name: 'AI 服务', exact: true })
  await expect(master).toBeEnabled()
  await page.route('**/fixture-api/ai/settings', async (route) => {
    if (route.request().method() !== 'POST') return route.fallback()
    state.models = []
    await route.fulfill({ status: 409, json: {} })
  })
  await page.locator('.ai-master-switch .ed-switch').click()
  await expect(master).toBeDisabled()
  await expect(master).not.toBeChecked()
  await expect(page.getByText('请先添加模型，再开启 AI 服务。')).toBeVisible()
})

test('开启成功但响应丢失时按服务端状态回显', async ({ page }) => {
  state.settings.enabled = false
  await page.reload()
  const master = page.getByRole('switch', { name: 'AI 服务', exact: true })
  await expect(master).toBeEnabled()
  await page.route('**/fixture-api/ai/settings', async (route) => {
    if (route.request().method() !== 'POST') return route.fallback()
    state.settings.enabled = true
    await route.abort('failed')
  })
  await page.locator('.ai-master-switch .ed-switch').click()
  await expect(master).toBeChecked()
  await expect(master).toBeEnabled()
})

test('关闭 AI 服务弹窗对齐原型，取消不提交、确认保留配置', async ({ page }) => {
  const master = page.locator('.ai-master-switch .ed-switch')
  await master.click()
  const dialog = page.locator('.ai-model-off-confirm')
  await expect(dialog).toContainText('关闭 AI 服务？')
  await expect(dialog.locator('.ai-disable-content')).toHaveText(
    '所有组织及后台任务将停止新的 AI 调用，现有配置保留。'
  )
  await expect(dialog.locator('.ed-message-box__status')).toHaveCount(1)
  await expect(dialog.getByRole('button', { name: '关闭服务', exact: true })).toHaveClass(
    /ed-button--danger/
  )
  await expect(dialog.getByText('影响范围', { exact: true })).toHaveCount(0)
  await expect
    .poll(() =>
      dialog.evaluate((element) => {
        let opacity = 1
        for (let node = element; node; node = node.parentElement)
          opacity *= Number(getComputedStyle(node).opacity)
        return opacity
      })
    )
    .toBe(1)
  await dialog.screenshot({ path: 'output/ai-off-confirm.png' })
  await dialog.getByRole('button', { name: '取消', exact: true }).click()
  await expect(page.getByRole('switch', { name: 'AI 服务', exact: true })).toBeChecked()
  expect(requests.filter((r) => r.path === '/ai/settings' && r.method === 'POST')).toHaveLength(0)
  await master.click()
  await dialog.getByRole('button', { name: '关闭服务', exact: true }).click()
  await expect(page.getByRole('switch', { name: 'AI 服务', exact: true })).not.toBeChecked()
  expect(requests.find((r) => r.path === '/ai/settings' && r.method === 'POST').body).toMatchObject(
    { enabled: false, defaultModelId: '1001', impactToken: 'synthetic-impact' }
  )
})

test('停用模型影响范围较长时使用标准滚动条并可查看全部内容', async ({ page }) => {
  const organizations = Array.from({ length: 40 }, (_, index) => `测试组织 ${index + 1}`)
  organizations[0] = `长组织${'a'.repeat(160)}`
  await page.route('**/fixture-api/ai/models/1001/impact**', (route) =>
    route.fulfill({
      json: {
        token: 'synthetic-impact',
        systemDefault: true,
        organizationCount: organizations.length,
        organizations
      }
    })
  )
  const first = page.getByRole('row').filter({ hasText: '通用模型' })
  await first.locator('.ed-switch').click()
  const dialog = page.locator('.ai-model-disable-confirm')
  const scroll = dialog.locator('.ed-scrollbar__wrap')
  await expect(scroll).toHaveCount(1)
  await expect(dialog.locator('.ed-scrollbar__bar.is-vertical')).toHaveCount(1)
  const last = dialog.getByRole('listitem').last()
  await expect(last).toHaveText('无组织调用与系统任务')
  for (const viewport of [
    { width: 1280, height: 720 },
    { width: 900, height: 600 }
  ]) {
    await page.setViewportSize(viewport)
    expect(await scroll.evaluate((element) => element.scrollHeight > element.clientHeight)).toBe(
      true
    )
    expect(await scroll.evaluate((element) => element.scrollWidth <= element.clientWidth)).toBe(true)
    const dialogBox = await dialog.boundingBox()
    const scrollBox = await scroll.boundingBox()
    expect(scrollBox.x + scrollBox.width).toBeLessThanOrEqual(dialogBox.x + dialogBox.width)
    await scroll.evaluate((element) => (element.scrollTop = 0))
    await scroll.hover()
    await page.mouse.wheel(0, 3000)
    await expect
      .poll(() => scroll.evaluate((element) => element.scrollTop + element.clientHeight))
      .toBeGreaterThan(800)
    expect(
      await last.evaluate((element) => {
        const bounds = element.getBoundingClientRect()
        const container = element.closest('.ed-scrollbar__wrap').getBoundingClientRect()
        return bounds.bottom <= container.bottom
      })
    ).toBe(true)
    await expect(dialog.getByRole('button', { name: '确认停用', exact: true })).toBeInViewport()
  }
  await dialog.getByRole('button', { name: '取消', exact: true }).click()
  await expect(first.getByRole('switch')).toBeChecked()
  expect(requests.filter((r) => r.path.endsWith('/enabled'))).toHaveLength(0)
})

test('默认清空与停用先确认，取消不写入；引用模型禁止删除', async ({ page }) => {
  const first = page.getByRole('row').filter({ hasText: '通用模型' })
  await first.getByRole('button', { name: '更多', exact: true }).click()
  await expect(page.getByRole('menuitem')).toHaveText(['取消默认', '删除'])
  await page.getByRole('menuitem', { name: '取消默认', exact: true }).click()
  await expect(page.getByText('清除系统默认模型？', { exact: true })).toBeVisible()
  await expect(page.getByText(/不会自动换用其他模型/)).toBeVisible()
  await page.getByRole('button', { name: '取消', exact: true }).click()
  expect(requests.filter((r) => r.path === '/ai/settings' && r.method === 'POST')).toHaveLength(0)
  await first.locator('.ed-switch').click()
  await expect(page.getByText('停用“通用模型”？', { exact: true })).toBeVisible()
  const disableDialog = page.locator('.ai-model-disable-confirm')
  await expect(disableDialog).toHaveClass(/ai-model-disable-confirm/)
  await expect(disableDialog.locator('.ed-message-box__status')).toHaveCount(1)
  await expect(disableDialog.getByRole('listitem')).toHaveText([
    '系统默认模型',
    '销售部',
    '研发部',
    '无组织调用与系统任务'
  ])
  await expect(disableDialog.getByRole('button', { name: '确认停用', exact: true })).toHaveClass(
    /ed-button--danger/
  )
  await expect
    .poll(() =>
      disableDialog.evaluate((element) => {
        let opacity = 1
        for (let node = element; node; node = node.parentElement)
          opacity *= Number(getComputedStyle(node).opacity)
        return opacity
      })
    )
    .toBe(1)
  await page.screenshot({ path: 'output/ai-disable-confirm.png' })
  await page.getByRole('button', { name: '取消', exact: true }).click()
  await expect(first.getByRole('switch')).toBeChecked()
  expect(requests.filter((r) => r.path.endsWith('/enabled'))).toHaveLength(0)
  const finance = page.getByRole('row').filter({ hasText: '财务内网模型' })
  await expect(finance.getByText('财务部（组织指定）', { exact: true })).toBeVisible()
  await finance.getByRole('button', { name: '更多', exact: true }).click()
  await page.getByRole('menuitem', { name: '删除', exact: true }).click()
  await expect(page.getByText('该模型仍被引用，无法删除', { exact: true })).toBeVisible()
  await expect(page.locator('.ai-impact-confirm .ed-message-box__status')).toHaveCount(1)
  await page.getByRole('button', { name: '知道了', exact: true }).click()
  expect(requests.filter((r) => r.method === 'DELETE')).toHaveLength(0)
  await page.route('**/fixture-api/ai/models/1001/enabled', (route) => {
    state.models[0].enabled = false
    return route.fallback()
  })
  await first.locator('.ed-switch').click()
  await page.getByRole('button', { name: '确认停用', exact: true }).click()
  await expect(first.getByRole('switch')).not.toBeChecked()
  expect(requests.find((r) => r.path === '/ai/models/1001/enabled').body).toEqual({
    expectedVersion: 0,
    enabled: false,
    impactToken: 'synthetic-impact'
  })
})

test('策略已保存但尚未生效时显示运行状态', async ({ page }) => {
  await page.getByRole('tab', { name: '使用设置', exact: true }).click()
  await page.getByRole('button', { name: '调用限制', exact: true }).click()
  await page.route('**/fixture-api/ai/settings', async (route) => {
    if (route.request().method() !== 'POST') return route.fallback()
    Object.assign(state.settings, route.request().postDataJSON(), {
      runtimeState: 'UPDATING',
      revision: 2,
      persistedRevision: 2,
      appliedRevision: 1
    })
    await route.fulfill({ json: state.settings })
  })
  await page.getByRole('dialog').getByRole('button', { name: '保存', exact: true }).click()
  await expect(page.getByRole('dialog')).not.toBeVisible()
  await expect(page.locator('.ai-service-page > .ed-alert')).toContainText('运行策略尚未生效')
})

test('社区能力隐藏整块组织配置，不请求组织接口，保留两项全局设置', async ({ page }) => {
  state.settings.organizationPolicyAvailable = false
  await page.reload()
  await page.getByRole('tab', { name: '使用设置', exact: true }).click()
  await expect(page.getByRole('heading', { name: '组织使用配置', exact: true })).toHaveCount(0)
  await expect(page.getByRole('button', { name: '批量配置', exact: true })).toHaveCount(0)
  await expect(page.getByRole('button', { name: '数据使用范围', exact: true })).toBeVisible()
  await expect(page.getByRole('button', { name: '调用限制', exact: true })).toBeVisible()
  expect(requests.filter((r) => r.path.startsWith('/ai/org-policies'))).toHaveLength(0)
})

test('社区历史组织引用不显示为当前使用范围，删除仍明确阻止', async ({ page }) => {
  state.settings.organizationPolicyAvailable = false
  Object.assign(state.models[1], {
    organizationReferences: 0,
    organizationNames: [],
    historicalOrganizationReferences: 1
  })
  await page.reload()
  const finance = page.getByRole('row').filter({ hasText: '财务内网模型' })
  await expect(finance.getByText('财务部（组织指定）', { exact: true })).toHaveCount(0)
  await finance.getByRole('button', { name: '更多', exact: true }).click()
  await page.getByRole('menuitem', { name: '删除', exact: true }).click()
  await expect(
    page
      .getByRole('dialog')
      .filter({ hasText: '“财务内网模型”仍被历史组织策略引用，暂时无法删除。' })
  ).toBeVisible()
  expect(requests.filter((r) => r.method === 'DELETE')).toHaveLength(0)
})

test('能力字段缺失时显示加载失败，不把未知状态当作社区模式', async ({ page }) => {
  delete state.settings.organizationPolicyAvailable
  await page.reload()
  await expect(page.getByText('加载失败，请重试。', { exact: true })).toBeVisible()
  expect(requests.filter((r) => r.path.startsWith('/ai/org-policies'))).toHaveLength(0)
})

const settingsWrites = () => requests.filter((r) => r.path === '/ai/settings' && r.method === 'POST')

const openLimits = async (page) => {
  await page.getByRole('tab', { name: '使用设置', exact: true }).click()
  const open = page.getByRole('button', { name: '调用限制', exact: true })
  await open.click()
  return { open, dialog: page.getByRole('dialog') }
}

test('管理员可保存每次提问的模型请求上限，拒绝非正整数', async ({ page }) => {
  const { open, dialog } = await openLimits(page)
  const input = dialog.getByRole('textbox', { name: '单次执行的模型请求上限' })
  const save = dialog.getByRole('button', { name: '保存', exact: true })
  await expect(input).toHaveValue('12')
  for (const invalid of ['0', '-1', '1.5', '']) {
    await input.fill(invalid)
    await save.click()
    await expect(input).toBeFocused()
    await expect(dialog.getByRole('alert')).toBeVisible()
  }
  for (const valid of ['1', '24']) {
    await input.fill(valid)
    await save.click()
    await expect(dialog).not.toBeVisible()
    expect(settingsWrites().at(-1).body.maxModelRequests).toBe(Number(valid))
    await open.click()
    await expect(input).toHaveValue(valid)
  }
})

test('旧服务仍可保存相邻设置，升级前不提交新限制', async ({ page }) => {
  delete state.settings.defaults
  delete state.settings.maxModelRequests
  await page.reload()
  await page.getByRole('tab', { name: '使用设置', exact: true }).click()
  await expect(page.getByRole('button', { name: '调用限制', exact: true })).toBeDisabled()
  await page.getByRole('button', { name: '数据使用范围', exact: true }).click()
  const dialog = page.getByRole('dialog')
  await dialog.locator('.ed-switch').click()
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  const saved = settingsWrites()[0].body
  expect(saved).toMatchObject({ allowSamples: true, requestTimeoutSeconds: 60 })
  expect(saved).not.toHaveProperty('maxModelRequests')
})

test('无配置权限时页面隐藏模型请求上限和保存入口', async ({ page }) => {
  await page.route('**/fixture-api/ai/settings', (route) =>
    route.fulfill({ status: 403, json: { msg: 'forbidden' } })
  )
  await page.reload()
  await page.getByRole('tab', { name: '使用设置', exact: true }).click()
  await expect(page.getByRole('alert')).toContainText('加载失败')
  await expect(page.getByRole('button', { name: '调用限制', exact: true })).toHaveCount(0)
  await expect(page.getByRole('textbox', { name: '单次执行的模型请求上限' })).toHaveCount(0)
  await expect(page.getByRole('button', { name: '保存', exact: true })).toHaveCount(0)
})

test('管理员在调用限制中保存独立后台任务容量', async ({ page }) => {
  const { dialog } = await openLimits(page)
  await dialog.getByRole('tab', { name: '并发与排队' }).click()
  const field = (name) => dialog.getByRole('textbox', { name, exact: true })
  await field('交互任务并发上限').fill('1')
  await field('后台任务并发上限').fill('100')
  await field('系统排队上限').fill('50')
  await field('每人排队上限').fill('5')
  await field('后台最长排队时间').fill('2')
  await field('交互最长排队时间').fill('601')
  await dialog.getByRole('tab', { name: '自动重试' }).click()
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(field('交互最长排队时间')).toBeFocused()
  await field('交互最长排队时间').fill('0')
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  expect(settingsWrites()[0].body.taskScheduling).toEqual({
    maxRunning: 100,
    maxQueued: 50,
    maxQueuedPerUser: 5,
    maxWaitSeconds: 120
  })
})

test('administrator saves bounded recovery policy with existing settings CAS', async ({ page }) => {
  const { dialog } = await openLimits(page)
  await dialog.getByRole('tab', { name: '自动重试' }).click()
  await expect(dialog.getByRole('textbox', { name: '每个步骤最多重试' })).toHaveValue('2')
  await dialog.getByRole('textbox', { name: '每个步骤最多重试' }).fill('0')
  const delay = dialog.getByRole('textbox', { name: '首次重试前等待' })
  await delay.fill('0.101')
  await dialog.getByRole('combobox', { name: '首次重试前等待单位' }).click()
  await page.getByRole('option', { name: '毫秒', exact: true }).click()
  await expect(delay).toHaveValue('101')
  await dialog.getByRole('tab', { name: '并发与排队' }).click()
  await dialog.getByRole('textbox', { name: '交互最长排队时间' }).fill('31')
  await dialog.getByRole('combobox', { name: '交互最长排队时间单位' }).click()
  await page.getByRole('option', { name: '分钟', exact: true }).click()
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  expect(settingsWrites()).toHaveLength(1)
  const [saved] = settingsWrites()
  expect(saved.body.recovery).toEqual({
    stepRetries: 0,
    attemptRetries: 3,
    initialDelayMillis: 101
  })
  expect(saved.body.interactiveMaxWaitSeconds).toBe(31)
  expect(saved.body.expectedVersion).toBe(0)
})

test('administrator saves independent retention with fixed-expiry explanation', async ({
  page
}) => {
  const { dialog } = await openLimits(page)
  await dialog.getByRole('tab', { name: '数据留存' }).click()
  await expect(dialog.getByRole('textbox', { name: '执行审计记录' })).toHaveValue('30')
  await expect(dialog.getByRole('textbox', { name: '任务结果与待投递通知' })).toHaveValue('7')
  await expect(
    dialog.getByText('已有记录的到期时间保持不变。', {
      exact: false
    })
  ).toBeVisible()
  await dialog.getByRole('textbox', { name: '执行审计记录' }).fill('')
  await expect(dialog.getByRole('alert')).toBeVisible()
  await dialog.getByRole('textbox', { name: '执行审计记录' }).fill('45')
  await dialog.getByRole('textbox', { name: '任务结果与待投递通知' }).fill('3')
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  const [saved] = settingsWrites()
  expect(saved.body.retention).toEqual({ auditDays: 45, deliveryDays: 3 })
  expect(saved.body.expectedVersion).toBe(0)
})

test('长度保留编辑文本和单位，拒绝近似整数，允许只改单位和恢复跟随', async ({ page }) => {
  const { open, dialog } = await openLimits(page)
  const input = dialog.getByRole('textbox', { name: '最大输入长度', exact: true })
  const output = dialog.getByRole('textbox', { name: '最大输出长度', exact: true })
  const save = dialog.getByRole('button', { name: '保存', exact: true })
  for (const invalid of ['oops', '0', '0.1K', '1.000000000000000000001M', '2048M']) {
    await input.fill(invalid)
    await expect(dialog.getByRole('alert')).toContainText('换算后须为')
  }
  await input.fill('64k')
  await output.fill('1.5M')
  await dialog.getByRole('tab', { name: '数据留存' }).click()
  await dialog.getByRole('tab', { name: '执行限制' }).click()
  await expect(input).toHaveValue('64k')
  await expect(dialog.getByText('65,536 个字符')).toBeVisible()
  await expect(dialog.getByText('每次请求 1,572,864 Token')).toBeVisible()
  await save.click()
  await expect(dialog).not.toBeVisible()
  expect(state.settings).toMatchObject({
    maxInputChars: 65536,
    maxInputCharsText: '64K',
    maxOutputTokens: 1572864,
    maxOutputTokensText: '1.5M'
  })
  await page.reload()
  await page.getByRole('tab', { name: '使用设置', exact: true }).click()
  await open.click()
  await expect(input).toHaveValue('64K')
  await expect(output).toHaveValue('1.5M')
  await output.fill('1536K')
  await save.click()
  await expect(dialog).not.toBeVisible()
  await open.click()
  await expect(output).toHaveValue('1536K')
  for (const name of ['最大输入长度模式', '最大输出长度模式']) {
    await dialog.getByRole('combobox', { name }).click()
    await page.getByRole('option', { name: '跟随模型', exact: true }).click()
  }
  await save.click()
  await expect(dialog).not.toBeVisible()
  expect(state.settings).toMatchObject({
    maxInputChars: 0,
    maxOutputTokens: 0,
    maxInputCharsText: '0',
    maxOutputTokensText: '0'
  })
})

test('恢复使用服务端默认值，取消不写入，继续编辑只保存四页设置及相邻必填项', async ({ page }) => {
  state.settings.defaults = { ...defaults, retention: { auditDays: 37, deliveryDays: 9 } }
  await page.reload()
  const { open, dialog } = await openLimits(page)
  const restore = dialog.getByRole('button', { name: '恢复默认值' })
  await restore.click()
  await dialog.getByRole('button', { name: '取消', exact: true }).click()
  await page.getByRole('button', { name: '放弃修改', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  expect(settingsWrites()).toHaveLength(0)
  await open.click()
  await expect(dialog.getByRole('textbox', { name: '最大输入长度' })).toHaveValue('30000')
  await restore.click()
  await dialog.getByRole('tab', { name: '数据留存' }).click()
  await expect(dialog.getByRole('textbox', { name: '执行审计记录' })).toHaveValue('37')
  await dialog.getByRole('textbox', { name: '任务结果与待投递通知' }).fill('11')
  await dialog.getByRole('button', { name: '保存', exact: true }).click()
  await expect(dialog).not.toBeVisible()
  expect(settingsWrites()).toHaveLength(1)
  expect(settingsWrites()[0].body).toEqual({
    ...defaults,
    retention: { auditDays: 37, deliveryDays: 11 },
    enabled: true,
    defaultModelId: '1001',
    allowSamples: false,
    expectedVersion: 0
  })
})

test('retired SQL assistant development route has no matching page', async ({ page }) => {
  await page.route('**/route-check', route =>
    route.fulfill({ contentType: 'text/html', body: '<div id="app"></div>' })
  )
  await page.goto('/route-check#/demo/ai-assistant')
  const matched = await page.evaluate(async () => {
    const { default: router } = await import('/src/router/index.ts')
    return router.resolve(location.hash.slice(1)).matched.map(route => route.path)
  })
  expect(matched).toEqual([])
})

for (const [action, path] of [
  ['测试并刷新模型', 'models/discover'],
  ['测试模型', 'models/test'],
  ['保存', 'models']
]) {
  test(`新增草稿过期后原地恢复：${action}`, async ({ page }) => {
    const dialog = await openNew(page)
    await dialog.getByPlaceholder('例如：通用分析模型').fill('草稿恢复')
    await dialog.getByRole('button', { name: '手动输入', exact: true }).click()
    await dialog.getByPlaceholder('请输入模型标识').fill('manual-model')
    await dialog.getByPlaceholder('选填，不含密钥或连接凭据').fill('合成说明')
    await dialog.getByRole('button', { name: '测试模型', exact: true }).click()
    await expect(dialog.getByText('测试通过', { exact: true })).toBeVisible()

    let renewals = 0
    await page.route('**/fixture-api/ai/models/drafts', (route) => {
      renewals++
      return route.fulfill({ json: { id: '2002', draftHandle: 'renewed-draft' } })
    })
    let attempts = 0
    await page.route('**/fixture-api/ai/' + path, (route) => {
      attempts++
      if (attempts > 1) return route.fallback()
      return action === '测试模型'
        ? route.fulfill({ json: { basic: true, structured: false, errorCode: 'draft_expired' } })
        : route.fulfill({ status: 400, json: { messageKey: 'i18n_ai_draft_expired' } })
    })
    await dialog.getByRole('button', { name: action, exact: true }).click()
    await expect(
      page.getByText(`配置会话已刷新，请再次点击“${action}”。直接保存将标记为未测试。`)
    ).toBeVisible()
    await expect(dialog.getByText('测试通过', { exact: true })).toHaveCount(0)
    expect(renewals).toBe(1)
    expect(attempts).toBe(1)
    await dialog.getByRole('button', { name: '保存', exact: true }).click()
    await expect(dialog).not.toBeVisible()
    const saves = requests.filter((r) => r.path === '/ai/models' && r.method === 'POST')
    expect(saves).toHaveLength(1)
    expect(saves[0].body).toMatchObject({
      id: '2002',
      draftHandle: 'renewed-draft',
      name: '草稿恢复',
      baseUrl: 'https://mock.invalid/v1',
      apiKey: 'synthetic-not-a-secret',
      processingNote: '合成说明',
      modelIdentifier: 'manual-model'
    })
    expect(saves[0].body.testProof).toBeUndefined()
  })
}

test('草稿刷新失败可重试，连接变化丢弃迟到的草稿响应', async ({ page }) => {
  const dialog = await openNew(page)
  await page.route('**/fixture-api/ai/models/discover', (route) =>
    route.fulfill({ status: 400, json: { messageKey: 'i18n_ai_draft_expired' } })
  )
  let count = 0
  let release
  const pending = new Promise((resolve) => {
    release = resolve
  })
  await page.route('**/fixture-api/ai/models/drafts', async (route) => {
    count++
    if (count === 1) return route.fulfill({ status: 503, json: {} })
    if (count === 2) await pending
    await route.fulfill({ json: { id: String(2001 + count), draftHandle: 'renewed-' + count } })
  })
  const discover = dialog.getByRole('button', { name: '测试并刷新模型' })
  const refresh = dialog.getByRole('button', { name: '刷新配置会话' })
  await discover.click()
  await expect(refresh).toBeEnabled()
  await refresh.click()
  await expect.poll(() => count).toBe(2)
  await dialog.getByPlaceholder('https://api.example.com/v1').fill('https://other.invalid/v1')
  release()
  await expect(refresh).toBeEnabled()
  await expect(discover).toBeDisabled()
  await refresh.click()
  await expect(page.getByText('配置会话已刷新，请重新输入 API Key。')).toBeVisible()
  const key = dialog.getByPlaceholder('请输入 API Key')
  await expect(key).toHaveValue('')
  await expect(discover).toBeDisabled()
  await key.fill('new-target-synthetic-key')
  await expect(discover).toBeEnabled()
  await discover.click()
  await expect.poll(() => count).toBe(4)
  await expect(discover).toBeEnabled()
})

test('草稿刷新途中切换工作空间，迟到响应不能恢复原表单', async ({ page }) => {
  const dialog = await openNew(page)
  let release
  const pending = new Promise((resolve) => {
    release = resolve
  })
  await page.route('**/fixture-api/ai/models/discover', (route) =>
    route.fulfill({ status: 400, json: { messageKey: 'i18n_ai_draft_expired' } })
  )
  await page.route('**/fixture-api/ai/models/drafts', async (route) => {
    await pending
    await route.fulfill({ json: { id: '2002', draftHandle: 'obsolete' } })
  })
  const request = page.waitForRequest('**/fixture-api/ai/models/drafts')
  await dialog.getByRole('button', { name: '测试并刷新模型' }).click()
  await request
  await page.evaluate(() => window.aiSwitchUser('workspace'))
  await expect(dialog).toHaveCount(0)
  const done = page.waitForResponse('**/fixture-api/ai/models/drafts')
  release()
  await done
  await expect(page.getByText(/配置会话已刷新/)).toHaveCount(0)
  await expect(page.getByPlaceholder('请输入 API Key')).toHaveCount(0)
})
