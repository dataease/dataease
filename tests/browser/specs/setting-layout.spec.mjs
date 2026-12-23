import { test, expect } from '@playwright/test'

test('split layout keeps configurable sidebar widths and the content alongside it', async ({ page }) => {
  await page.goto('/')
  for (const [id, width] of [['default-split', 269], ['map-split', 200]]) {
    const split = page.locator(`#${id}`)
    const sidebar = split.locator('aside')
    const content = split.locator('main')
    await expect(sidebar).toHaveCSS('width', `${width}px`)
    await expect(sidebar).toHaveCSS('flex-shrink', '0')
    const sidebarBox = await sidebar.boundingBox()
    const contentBox = await content.boundingBox()
    expect(contentBox.x).toBeCloseTo(sidebarBox.x + width, 0)
  }
})

test('stack, header and toolbar preserve spacing, scrolling and slot interactions', async ({ page }) => {
  await page.goto('/')
  const stack = page.locator('.setting-card-stack-layout')
  const cards = stack.locator('.setting-stack-item')
  await expect(stack).toHaveCSS('overflow-y', 'auto')
  await expect(cards.nth(1)).toHaveCSS('margin-top', '16px')
  await expect.poll(() => stack.evaluate(el => el.scrollHeight > el.clientHeight)).toBe(true)
  await stack.evaluate(el => (el.scrollTop = el.scrollHeight))
  await expect.poll(() => stack.evaluate(el => el.scrollTop)).toBeGreaterThan(0)

  await page.getByRole('button', { name: 'Clicked 0' }).click()
  await page.getByRole('button', { name: 'Add' }).click()
  await expect(page.getByRole('button', { name: 'Clicked 2' })).toBeVisible()
  await expect(page.locator('.setting-table-toolbar .ed-input')).toHaveCSS('width', '300px')
  await page.getByPlaceholder('Search').fill('value')
  await expect(page.getByPlaceholder('Search')).toHaveValue('value')
})
