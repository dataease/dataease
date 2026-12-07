import { test, expect } from '@playwright/test'

async function open(page, query = '') {
  const requests = []
  await page.route('**/fixture/move', async route => {
    requests.push(route.request().postDataJSON())
    await route.fulfill({ status: 200 })
  })
  await page.goto('/' + query)
  await page.getByRole('button', { name: '打开移动弹窗' }).click()
  const dialog = page.getByRole('dialog', { name: '移动到', exact: true })
  await expect(dialog).toBeVisible()
  return { dialog, requests, submit: dialog.getByRole('button', { name: '确定', exact: true }) }
}

test('locates the parent, sorts siblings and restores the selection after clearing search', async ({ page }) => {
  const { dialog, requests, submit } = await open(page)
  const tree = dialog.getByRole('tree')
  const names = tree.locator('.move-node-name')
  const search = dialog.getByRole('textbox', { name: '搜索' })
  await expect(dialog.locator('.resource-move-dialog')).toHaveCSS('width', '600px')
  await expect(tree.getByText('当前位置')).toBeVisible()
  await expect(tree.getByText('M 当前父目录')).toBeVisible()
  await expect(tree.getByText('应排除的后代')).toHaveCount(0)
  await expect(submit).toBeDisabled()
  await tree.getByText('M 当前父目录').click()
  await tree.getByText('A 只读目录').click()
  await expect(submit).toBeDisabled()
  await expect(names).toHaveText(['根目录', 'Z 同组织', 'Z 备选', 'M 当前父目录', 'A 归档', 'A 只读目录', 'M 跨组织'])
  await tree.getByText('A 归档').click()
  const keepUser = dialog.getByRole('checkbox', { name: '保留原用户授权' })
  await expect(keepUser).toBeChecked()
  await dialog.getByText('保留原用户授权', { exact: true }).click()

  for (const [sort, expected] of [
    ['按名称升序', ['根目录', 'A 只读目录', 'M 跨组织', 'Z 同组织', 'A 归档', 'M 当前父目录', 'Z 备选']],
    ['按名称降序', ['根目录', 'Z 同组织', 'Z 备选', 'M 当前父目录', 'A 归档', 'M 跨组织', 'A 只读目录']],
    ['原始顺序', ['根目录', 'Z 同组织', 'Z 备选', 'M 当前父目录', 'A 归档', 'A 只读目录', 'M 跨组织']]
  ]) {
    await dialog.getByRole('button', { name: '排序' }).click()
    await page.getByRole('menuitem', { name: sort }).click()
    await expect(names).toHaveText(expected)
    await expect(tree.locator('.move-selected .move-node-name')).toHaveText('A 归档')
    await expect(keepUser).not.toBeChecked()
  }

  await search.fill('12345')
  await expect(dialog.getByText('没有找到相关内容')).toBeVisible()
  await expect(submit).toBeDisabled()
  await search.fill('Z 备选')
  await expect(tree.getByText('Z 备选')).toBeVisible()
  await expect(submit).toBeDisabled()
  await search.clear()
  await expect(tree.locator('.move-selected .move-node-name')).toHaveText('A 归档')
  await expect(submit).toBeEnabled()
  await tree.getByText('M 当前父目录').click()
  await expect(tree.locator('.move-selected .move-node-name')).toHaveText('M 当前父目录')
  await expect(submit).toBeDisabled()
  expect(requests).toHaveLength(0)
  await tree.getByText('A 归档').click()
  await expect(keepUser).not.toBeChecked()
  await submit.click()
  await expect(dialog).toBeHidden()
  expect(requests).toEqual([expect.objectContaining({ pid: '24', keepUser: false, keepRole: true })])
})

test('cross-organization cancel preserves options and double activation submits only once', async ({ page }) => {
  const { dialog, requests, submit } = await open(page, '?kind=spreadsheet')
  await dialog.getByText('M 跨组织', { exact: true }).click()
  const keepUser = dialog.getByRole('checkbox', { name: '保留原用户授权' })
  const keepRole = dialog.getByRole('checkbox', { name: '保留原角色授权' })
  await expect(keepUser).not.toBeChecked()
  await expect(keepRole).not.toBeChecked()
  await dialog.getByText('保留原用户授权', { exact: true }).click()
  await submit.evaluate(button => { button.click(); button.click() })
  const confirmation = page.getByRole('dialog').filter({ hasText: '是否跨组织移动？' }).filter({ visible: true })
  await expect(confirmation).toHaveCount(1)
  await confirmation.getByRole('button', { name: '取消' }).click()
  await expect(confirmation).toHaveCount(0)
  await expect(keepUser).toBeChecked()
  expect(requests).toHaveLength(0)
  await dialog.getByText('M 当前父目录').click()
  await expect(submit).toBeDisabled()
  await expect(confirmation).toHaveCount(0)
  expect(requests).toHaveLength(0)
  await dialog.getByText('M 跨组织', { exact: true }).click()
  await dialog.getByText('保留原用户授权', { exact: true }).click()
  await submit.click()
  await confirmation.getByRole('button', { name: '确定' }).evaluate(button => { button.click(); button.click() })
  await expect(dialog).toBeHidden()
  expect(requests).toEqual([expect.objectContaining({
    pid: '51', expectedSourceOrgId: '7', expectedTargetOrgId: '8', keepUser: true, keepRole: false
  })])
})

test('tooltips are focusable before choosing a target without toggling the checkbox', async ({ page }) => {
  const { dialog } = await open(page)
  const keepUser = dialog.getByRole('checkbox', { name: '保留原用户授权' })
  const tip = dialog.getByRole('button', { name: /^勾选后，保留直接授予用户/ })
  await expect(keepUser).toBeDisabled()
  await tip.hover()
  await expect(page.getByRole('tooltip').filter({ hasText: '旧路径继承的权限失效' })).toBeVisible()
  await dialog.getByRole('textbox', { name: '搜索' }).hover()
  await expect(page.getByRole('tooltip').filter({ hasText: '旧路径继承的权限失效' })).toBeHidden()
  await tip.focus()
  await expect(page.getByRole('tooltip').filter({ hasText: '旧路径继承的权限失效' })).toBeVisible()
  await tip.press('Enter')
  await expect(keepUser).not.toBeChecked()
})

test('community uses the same tree without authorization options or inter-organization confirmation', async ({ page }) => {
  const { dialog, requests, submit } = await open(page, '?edition=community')
  await expect(dialog.getByRole('checkbox')).toHaveCount(0)
  await dialog.getByText('M 跨组织', { exact: true }).click()
  await submit.click()
  await expect(dialog).toBeHidden()
  expect(requests).toEqual([{ id: '90000000000000002', pid: '51', name: '待移动目录', expectedSourcePid: 22, type: 'dashboard', nodeType: 'folder' }])
})

test('folder load failure is distinct from an empty search result', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 720 })
  const { dialog, submit } = await open(page, '?mode=failure')
  await expect(dialog.locator('.resource-move-dialog')).toHaveCSS('width', '358px')
  await expect(dialog.getByText('目标目录加载失败，请重新打开后重试。')).toBeVisible()
  await expect(dialog.getByText('没有找到相关内容')).toHaveCount(0)
  await expect(submit).toBeDisabled()
})
