import { test, expect } from '@playwright/test'

test('table details uses a 16px refresh icon, a toolbar divider and single header borders', async ({
  page
}) => {
  const errors = []
  page.on('pageerror', error => errors.push(error.message))

  await page.goto('/')
  const dialog = page.getByRole('dialog')
  await expect(dialog).toBeVisible()

  const toolbar = dialog.locator('.table-details-toolbar')
  await expect(toolbar).toHaveCSS('border-bottom-width', '1px')
  await expect(toolbar).toHaveCSS('border-bottom-color', 'rgba(31, 35, 41, 0.15)')

  const refreshIcon = dialog.getByRole('button', { name: '刷新' }).locator('.ed-icon svg')
  await expect(refreshIcon).toHaveCSS('width', '16px')
  await expect(refreshIcon).toHaveCSS('height', '16px')

  const header = dialog.locator('.ed-table__header-wrapper')
  await expect(header).toHaveCSS('border-top-width', '0px')
  await expect(dialog.locator('th.ed-table__cell').first()).toHaveCSS('border-bottom-width', '1px')

  await dialog.getByRole('tab', { name: '字段详情' }).click()
  await expect(header).toHaveCSS('border-top-width', '0px')
  await expect(dialog.locator('th.ed-table__cell').first()).toHaveCSS('border-bottom-width', '1px')
  expect(errors).toEqual([])
})

test('table detail tabs and controls align like the dataset editor toolbar', async ({ page }) => {
  await page.goto('/')
  const dialog = page.getByRole('dialog')
  const toolbar = dialog.locator('.table-details-toolbar')
  const refresh = dialog.getByRole('button', { name: '刷新' })

  for (const name of ['数据预览', '字段详情']) {
    const tab = dialog.getByRole('tab', { name })
    await tab.click()
    await expect(tab).toHaveCSS('font-size', '14px')
    const boxes = await Promise.all([toolbar.boundingBox(), tab.boundingBox(), refresh.boundingBox()])
    const [bar, tabBox, button] = boxes
    expect(bar.height).toBe(56)
    expect(Math.abs(tabBox.y + tabBox.height / 2 - button.y - button.height / 2)).toBeLessThan(1)
    expect(Math.abs(bar.y + bar.height - 1 - button.y - button.height - 11.5)).toBeLessThan(1)
    if (name === '字段详情') {
      const input = await dialog.getByPlaceholder('搜索字段').boundingBox()
      expect(Math.abs(input.y + input.height / 2 - button.y - button.height / 2)).toBeLessThan(1)
    }
  }
})
