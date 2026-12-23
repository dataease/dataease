import { test, expect } from '@playwright/test'

test('organization uses the shared split layout while retaining its sidebar and scroll area', async ({
  page
}) => {
  await page.goto('/')
  const layout = page.locator('.sys-org-container.setting-split-layout')
  const sidebar = layout.locator('.org-tree-panel')
  const content = layout.locator('.org-member-panel')
  await expect(sidebar).toHaveCSS('width', '269px')
  await expect(sidebar).toHaveCSS('flex-shrink', '0')
  await expect(layout.locator('.org-tree-body .ed-scrollbar__wrap')).toBeVisible()
  const sidebarBox = await sidebar.boundingBox()
  const contentBox = await content.boundingBox()
  expect(contentBox.x).toBeCloseTo(sidebarBox.x + sidebarBox.width, 0)
})

test('organization menu stays anchored while scrolling and hides when its node leaves the tree', async ({
  page
}) => {
  await page.goto('/')
  const tree = page.locator('.org-tree-body .ed-scrollbar__wrap')
  const node = page.locator('.custom-tree-node').filter({ hasText: '组织5' })
  await node.hover()
  await node.locator('.ed-dropdown').click()
  const menu = page.locator('.org-node-menu:visible')
  await expect(menu).toBeVisible()

  await page.mouse.move(700, 200)
  await expect(node.locator('.icon-more')).toBeVisible()
  const before = await node.locator('.ed-dropdown').boundingBox()
  const popupBefore = await menu.boundingBox()
  await tree.evaluate(element => {
    element.scrollTop = 40
  })
  await expect
    .poll(async () => (await node.locator('.ed-dropdown').boundingBox()).y)
    .toBeLessThan(before.y)
  await expect(menu).toBeVisible()
  await expect.poll(async () => {
    const anchor = await node.locator('.ed-dropdown').boundingBox()
    const popup = await menu.boundingBox()
    return Math.abs(popup.x - anchor.x - anchor.width)
  }).toBeLessThan(12)
  await expect.poll(async () => {
    const anchor = await node.locator('.ed-dropdown').boundingBox()
    const popup = await menu.boundingBox()
    return Math.abs((popup.y - popupBefore.y) - (anchor.y - before.y))
  }).toBeLessThan(2)

  await tree.evaluate(element => {
    element.scrollTop = 400
  })
  await expect(page.locator('.org-node-menu')).toHaveAttribute('data-popper-reference-hidden', 'true')
  await expect(page.locator('.org-node-menu')).toBeHidden()

  await tree.evaluate(element => {
    element.scrollTop = 0
  })
  await expect(page.locator('.org-node-menu')).toHaveAttribute(
    'data-popper-reference-hidden',
    'false'
  )
  await expect(menu).toBeVisible()

  const nextNode = page.locator('.custom-tree-node').filter({ hasText: '组织6' })
  await nextNode.hover()
  await nextNode.locator('.ed-dropdown').click()
  await expect(nextNode).toHaveClass(/menu-open/)
  await expect(node).not.toHaveClass(/menu-open/)
  await expect(page.locator('.org-node-menu:visible')).toHaveCount(1)
})

test('organization with a whitespace-only name still exposes hover actions', async ({ page }) => {
  await page.goto('/')
  const node = page
    .locator('.custom-tree-node')
    .filter({ has: page.locator('.tree-node-label', { hasText: /^\s+$/ }) })
  await expect(node).toHaveCount(1)

  await node.hover()
  await expect(node.locator('.icon-more')).toBeVisible()

  await node.locator('.ed-dropdown').click()
  await expect(page.locator('.org-node-menu:visible')).toBeVisible()
})
