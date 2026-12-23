import { test, expect } from '@playwright/test'

async function open(page, query = '', response = { status: 200 }) {
  const requests = []
  await page.route('**/fixture/move', async route => {
    requests.push(route.request().postDataJSON())
    await route.fulfill(response)
  })
  await page.goto('/' + query)
  await page.getByRole('button', { name: '打开移动弹窗' }).click()
  const dialog = page.getByRole('dialog', { name: '移动到', exact: true })
  await expect(dialog).toBeVisible()
  return { dialog, requests, submit: dialog.getByRole('button', { name: '确定', exact: true }) }
}

test('locates the parent, sorts siblings and restores the selection after clearing search', async ({ page }) => {
  await page.setViewportSize({ width: 1440, height: 900 })
  const { dialog, requests, submit } = await open(page)
  const tree = dialog.getByRole('tree')
  const names = tree.locator('.move-node-name')
  const search = dialog.getByRole('textbox', { name: '搜索' })
  await expect(dialog.locator('.resource-move-dialog')).toHaveCSS('width', '600px')
  await expect(dialog.locator('.resource-move-dialog')).toHaveCSS('height', '618px')
  await expect(dialog.locator('.ed-dialog__header')).toHaveCSS('padding-bottom', '24px')
  await expect(dialog.locator('.move-directory')).toHaveCSS('height', '368px')
  await expect(dialog.locator('.move-directory')).toHaveCSS('padding-bottom', '8px')
  await expect(dialog.locator('.move-directory')).toHaveCSS(
    'box-shadow',
    'rgb(222, 224, 227) 0px 0px 0px 1px inset'
  )
  await expect(dialog.locator('.move-options')).toHaveCSS('margin-top', '16px')
  await expect(submit).toHaveCSS('margin-left', '10px')
  await expect(
    dialog.getByText('下级目录及资源一并移动，内部层级保持不变。', { exact: true })
  ).toHaveCount(0)
  await expect(tree.getByText('当前位置')).toBeVisible()
  await expect(tree.locator('.move-selected .move-node-name')).toHaveCSS('color', 'rgb(51, 112, 255)')
  await expect(dialog.locator('.move-options')).toHaveCSS('row-gap', '8px')
  await expect(tree.getByText('M 当前父目录')).toBeVisible()
  await expect(tree.getByText('应排除的后代')).toHaveCount(0)
  await expect(submit).toBeDisabled()
  await tree.getByText('M 当前父目录').click()
  await tree.getByText('A 只读目录').click()
  await expect(submit).toBeDisabled()
  await expect(names).toHaveText(['根目录', 'Z 同组织', 'Z 备选', 'M 当前父目录', 'A 归档', 'A 只读目录', 'M 跨组织'])
  await tree.getByText('A 归档').click()
  const permissionLabels = dialog.locator('.move-option .ed-checkbox__label')
  await expect(permissionLabels).toHaveCount(3)
  for (const label of await permissionLabels.all()) {
    await expect(label).toHaveCSS('font-weight', '400')
  }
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
  const emptyText = dialog.getByText('没有找到相关内容')
  await expect(emptyText).toBeVisible()
  await expect(emptyText).toHaveCSS('color', 'rgb(100, 106, 115)')
  await expect(emptyText).toHaveCSS('line-height', '22px')
  await expect(submit).toBeDisabled()
  await search.fill('Z 备选')
  await expect(tree.getByText('Z 备选')).toBeVisible()
  await expect(submit).toBeDisabled()
  await search.clear()
  await expect(tree.locator('.move-selected .move-node-name')).toHaveText('A 归档')
  await expect(submit).toBeEnabled()
  await expect(submit).toHaveCSS('background-color', 'rgb(51, 112, 255)')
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
  await expect(dialog.getByText('下级目录及资源一并移动，内部层级保持不变。')).toBeVisible()
  await dialog.getByText('M 跨组织', { exact: true }).click()
  await submit.click()
  await expect(dialog).toBeHidden()
  expect(requests).toEqual([{ id: '90000000000000002', pid: '51', name: '待移动目录', expectedSourcePid: 22, type: 'dashboard', nodeType: 'folder' }])
})

test('current location badge meets the contrast requirement for 12px text', async ({ page }) => {
  const { dialog } = await open(page)
  const badge = dialog.getByText('当前位置', { exact: true })
  await expect(badge).toBeVisible()
  await expect(badge).toHaveCSS('font-size', '12px')
  await expect(badge).toHaveCSS('background-color', 'rgb(255, 241, 223)')
  const contrast = await badge.evaluate(element => {
    const style = getComputedStyle(element)
    const luminance = color => {
      const rgb = /^rgb\((\d+), (\d+), (\d+)\)$/.exec(color)
      if (!rgb) throw new Error(`Expected an opaque sRGB color: ${color}`)
      const [r, g, b] = rgb.slice(1).map(channel => {
        const value = Number(channel) / 255
        return value <= 0.04045 ? value / 12.92 : ((value + 0.055) / 1.055) ** 2.4
      })
      return 0.2126 * r + 0.7152 * g + 0.0722 * b
    }
    const foreground = luminance(style.color)
    const background = luminance(style.backgroundColor)
    return (Math.max(foreground, background) + 0.05) / (Math.min(foreground, background) + 0.05)
  })
  expect(contrast).toBeGreaterThanOrEqual(4.5)
})

test('selected folder and confirmation button use enterprise theme colors', async ({ page }) => {
  const { dialog, submit } = await open(page)
  await page.evaluate(() => {
    const root = document.documentElement.style
    root.setProperty('--ed-color-primary', '#a03250')
    root.setProperty('--ed-color-primary-1a', '#a032501a')
    root.setProperty('--ed-color-primary-light-3', '#ae516a')
    root.setProperty('--ed-color-primary-light-5', '#c68496')
  })
  await dialog.getByText('A 归档', { exact: true }).click()
  const selected = dialog.locator('.ed-tree-node__content:has(> .move-selected)')
  await expect(selected).toHaveCSS('background-color', 'rgba(160, 50, 80, 0.1)')
  await expect(selected.locator('.move-node-name')).toHaveCSS('color', 'rgb(160, 50, 80)')
  await expect(submit).toBeEnabled()
  await expect(submit).toHaveCSS('background-color', 'rgb(160, 50, 80)')
  await expect(submit).toHaveCSS('border-top-color', 'rgb(160, 50, 80)')
  await dialog.getByRole('button', { name: '取消', exact: true }).focus()
  await page.keyboard.press('Tab')
  await expect(submit).toBeFocused()
  await expect(submit).toHaveCSS('outline-color', 'rgb(198, 132, 150)')
  await submit.hover()
  await expect(submit).toHaveCSS('background-color', 'rgb(174, 81, 106)')
})

test('a directory containing only resources offers cascade and submits the selected value', async ({ page }) => {
  const { dialog, requests, submit } = await open(page, '?source=leaf-only')
  const label = '同步处理下级目录及资源授权'
  const cascade = dialog.getByRole('checkbox', { name: label })
  await expect(dialog.getByText(label, { exact: true })).toBeVisible()
  await expect(cascade).not.toBeChecked()
  await expect(dialog.getByText('下级目录及资源一并移动，内部层级保持不变。')).toHaveCount(0)
  await dialog.getByText('A 归档', { exact: true }).click()
  await dialog.getByText(label, { exact: true }).click()
  await expect(cascade).toBeChecked()
  await submit.click()
  await expect(dialog).toBeHidden()
  expect(requests).toEqual([expect.objectContaining({ nodeType: 'folder', pid: '24', cascade: true })])
})

for (const source of ['empty', 'leaf']) {
  test(`enterprise scope hint with source type ${source}`, async ({ page }) => {
    const { dialog, requests, submit } = await open(page, `?source=${source}`)
    await expect(dialog.getByRole('checkbox')).toHaveCount(2)
    await expect(dialog.getByRole('checkbox', { name: '同步处理下级目录及资源' })).toHaveCount(0)
    const hint = dialog.getByText('下级目录及资源一并移动，内部层级保持不变。', {
      exact: true
    })
    if (source === 'leaf') await expect(hint).toHaveCount(0)
    else await expect(hint).toBeVisible()
    await dialog.getByText('A 归档', { exact: true }).click()
    await submit.click()
    await expect(dialog).toBeHidden()
    expect(requests).toEqual([
      expect.objectContaining({ nodeType: source === 'leaf' ? 'leaf' : 'folder', cascade: false })
    ])
  })
}

test('a folder with no visible children shows the server denial without exposing hidden resources', async ({ page }) => {
  const message = '目录中存在你无权授权的资源或子目录'
  const { dialog, requests, submit } = await open(page, '?source=hidden', {
    status: 403,
    json: { msg: message, category: 'FORBIDDEN', messageKey: 'i18n_move_descendant_forbidden' }
  })
  await expect(dialog.getByRole('checkbox', { name: '同步处理下级目录及资源' })).toHaveCount(0)
  await dialog.getByText('A 归档', { exact: true }).click()
  await submit.click()
  await expect(page.getByText(message, { exact: true })).toBeVisible()
  await expect(dialog).toBeVisible()
  await expect(submit).toBeEnabled()
  expect(requests).toEqual([expect.objectContaining({ nodeType: 'folder', cascade: false })])
})

test('folder load failure is distinct from an empty search result', async ({ page }) => {
  await page.setViewportSize({ width: 390, height: 720 })
  const { dialog, submit } = await open(page, '?mode=failure')
  await expect(dialog.locator('.resource-move-dialog')).toHaveCSS('width', '358px')
  await expect(dialog.getByText('目标目录加载失败，请重新打开后重试。')).toBeVisible()
  await expect(dialog.getByText('没有找到相关内容')).toHaveCount(0)
  await expect(submit).toBeDisabled()
})

for (const [kind, key, original, expected, closes] of [
  ['dashboard', 'i18n_error_conflict', '请确认是否覆盖', '请刷新资源列表，然后重新选择目标目录。', true],
  ['dataV', 'i18n_error_conflict', '请确认是否覆盖', '请刷新资源列表，然后重新选择目标目录。', true],
  ['dataV', 'i18n_move_visualization_metadata_mismatch', '移动失败：资源的目录或组织记录不一致，请联系管理员核对。', '请联系管理员核对', true],
  ['dataV', 'i18n_resource_name_repeat', '目标目录下已存在同名资源', '目标目录下已存在同名资源', false],
  ['dataset', 'i18n_error_conflict', '原始冲突提示', '原始冲突提示', true]
]) {
  test(`move conflict feedback for ${kind} and ${key}`, async ({ page }) => {
    const { dialog, submit, requests } = await open(page, `?kind=${kind}&source=leaf`, {
      status: 409,
      json: { category: 'CONFLICT', code: 50005, messageKey: key, msg: original }
    })
    await dialog.getByText('A 归档').click()
    await submit.click()
    await expect(page.locator('.ed-message')).toContainText(expected)
    if (closes) await expect(dialog).toBeHidden()
    else await expect(dialog).toBeVisible()
    expect(requests).toHaveLength(1)
  })
}
