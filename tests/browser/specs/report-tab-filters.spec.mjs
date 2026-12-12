import { test, expect } from '@playwright/test'

const open = (page) =>
  page.getByRole('button', { name: 'report.form.filter' }).click()
const confirm = (page) =>
  page.getByRole('button', { name: 'commons.confirm', exact: true }).click()
const rows = (page) => page.locator('.table-container-condition .ed-table__row')
const edit = async (page, row, value) => {
  const button = row.getByRole('button').first()
  await button.click()
  await page.locator('.condition-value-input input:visible').fill(value)
  await button.click()
}

test.beforeEach(async ({ page }) => {
  await page.goto('/')
  await page.getByRole('button', { name: 'report.form.filter' }).waitFor()
})

test('仪表板同名条件按 Tab 区分，修改非当前页分组里的条件后按 ID 保存重开', async ({
  page,
}) => {
  await page.evaluate(() => window.headerTest.reopen())
  await page.locator('.ed-select.dv-selector').click()
  await page.getByRole('treeitem', { name: '合成仪表板' }).click()
  await open(page)
  const stock = rows(page).filter({ hasText: '库存' })
  await expect(rows(page)).toContainText(['地区', '销售 / 地区', '库存 / 地区'])
  await edit(page, stock, '华南')
  await confirm(page)
  const saved = await page.evaluate(() => window.headerTest.save())
  expect(
    saved.reportFilter.map(({ filterId, filterInfo }) => {
      const filter = JSON.parse(filterInfo)
      return [
        filterId,
        filter.name,
        filter.defaultConditionValueF,
        filter.conditionValueF,
      ]
    }),
  ).toEqual([
    ['100', '地区', '全部', '全部'],
    ['101', '地区', '华东', '华东'],
    ['102', '地区', '华南', '华南'],
  ])
  await page.evaluate((value) => window.headerTest.reopen(value), saved)
  await open(page)
  await expect(stock).toContainText('华南')
  await expect(rows(page).filter({ hasText: '销售' })).toContainText('华东')
})

test('大屏 Tab 含未配置的查询组件和空页时仍可配置其他条件', async ({
  page,
}) => {
  await page.evaluate(() => {
    const { canvas, reopen } = window.headerTest
    const data = JSON.parse(canvas.componentData)
    data[1].propValue.unshift(
      { title: '空页' },
      {
        title: '未配置',
        componentData: [{ component: 'VQuery', propValue: '' }],
      },
    )
    canvas.componentData = JSON.stringify(data)
    reopen({ rid: 'dv', rtid: 1 })
  })
  await open(page)
  await expect(rows(page)).toHaveCount(3)
  await edit(page, rows(page).nth(1), '西南')
  await confirm(page)
  const saved = await page.evaluate(() => window.headerTest.save())
  expect(saved.rtid).toBe(1)
  expect(
    JSON.parse(saved.reportFilter[1].filterInfo).defaultConditionValueF,
  ).toBe('西南')
})

test('同名必填条件为空时提示对应 Tab，补齐后可确认', async ({ page }) => {
  await open(page)
  await edit(page, rows(page).last(), '')
  await confirm(page)
  await expect(page.locator('.ed-message')).toContainText('库存 / 地区')
  await edit(page, rows(page).last(), '西北')
  await confirm(page)
  await expect(rows(page)).toHaveCount(0)
})

test('还原单项后再次编辑不会改掉原值，取消保留上次确认的设置', async ({
  page,
}) => {
  const stock = rows(page).filter({ hasText: '库存' })
  const reset = async () => {
    await stock.getByRole('button').last().click()
    await page.getByRole('button', { name: 'dataset.confirm' }).click()
    await expect(stock).toContainText('华北')
  }
  await open(page)
  await edit(page, stock, '华南')
  await confirm(page)
  await expect(rows(page)).toHaveCount(0)
  await open(page)
  await reset()
  await edit(page, stock, '西南')
  await reset()
  await page.getByRole('button', { name: 'common.cancel', exact: true }).click()
  await expect(rows(page)).toHaveCount(0)
  await open(page)
  await expect(stock).toContainText('华南')
  await expect(rows(page).filter({ hasText: '销售' })).toContainText('华东')
})

test('直接保存时能定位分组中嵌套 Tab 的空必填条件', async ({ page }) => {
  await page.evaluate(() => {
    const { canvas, reopen } = window.headerTest
    const data = JSON.parse(canvas.componentData)
    const group = data[1].propValue[1].componentData[0]
    group.propValue[0].propValue[0].defaultConditionValueF = ''
    group.propValue = [
      {
        component: 'DeTabs',
        propValue: [{ title: '明细', componentData: group.propValue }],
      },
    ]
    canvas.componentData = JSON.stringify(data)
    reopen({ rid: 'dv' })
  })
  await expect(
    page.getByText('合成仪表板', { exact: true }).filter({ visible: true }),
  ).toBeVisible()
  expect(await page.evaluate(() => window.headerTest.save())).toBe(false)
  await expect(page.locator('.ed-message')).toContainText('库存 / 明细 / 地区')
})
