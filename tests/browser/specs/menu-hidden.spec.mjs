import { test, expect } from '@playwright/test'
import { fixtureScript } from '../fixtures/menu-hidden.mjs'

for (const typeCode of [0, 7]) {
  test(`hidden ancestors hide all descendants for role type ${typeCode}`, async ({ page }) => {
    await page.setContent('<body></body>')
    await page.addScriptTag({ content: fixtureScript })
    const rows = await page.evaluate(type => window.renderMenu(type), typeCode)
    for (const id of ['7', '8', '21', '22', '23', '24', 'future-group', 'future-leaf']) {
      await expect(page.locator(`[data-menu-id="${id}"]`)).toHaveCount(0)
    }
    await expect(page.getByText('工作台', { exact: true })).toBeVisible()
    await expect(page.getByText('工具箱', { exact: true })).toBeVisible()
    for (const id of ['13', '62', '63']) {
      await expect(page.locator(`[data-menu-id="${id}"]`)).toHaveCount(typeCode === 0 ? 0 : 1)
    }
    expect(rows.find(row => row.id === 'other')).toEqual({ id: 'other', disabled: true })
  })
}

test('permission reload restores menus when switching to an unrestricted role', async ({
  page
}) => {
  await page.setContent('<body></body>')
  await page.addScriptTag({ content: fixtureScript })
  await page.evaluate(() => window.renderMenu(0))
  await expect(page.getByText('概览', { exact: true })).toHaveCount(0)
  await page.evaluate(() => window.renderMenu(9))
  for (const name of ['组织管理中心', '同步管理', '概览', '数据连接管理', '任务管理']) {
    await expect(page.getByText(name, { exact: true })).toBeVisible()
  }
  await page.evaluate(() => window.renderMenu(7))
  await expect(page.getByText('概览', { exact: true })).toHaveCount(0)
  await expect(page.getByText('报告', { exact: true })).toBeVisible()
})
