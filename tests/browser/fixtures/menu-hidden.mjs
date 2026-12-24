import { readFileSync } from 'node:fs'
import ts from '../../../core/core-frontend/node_modules/typescript/lib/typescript.js'

const component = readFileSync(
  new URL('../../../core/core-frontend/src/views/menu/system/auth/UserConfig.vue', import.meta.url),
  'utf8'
)
const table = readFileSync(
  new URL(
    '../../../core/core-frontend/src/views/menu/system/auth/permissionTable.ts',
    import.meta.url
  ),
  'utf8'
)
const script = component.match(/<script[^>]*>([\s\S]*?)<\/script>/)[1]
const extract = (source, names) => {
  const ast = ts.createSourceFile('fixture.ts', source, ts.ScriptTarget.Latest, true)
  return names
    .map(name => {
      const statement = ast.statements.find(
        node =>
          ts.isVariableStatement(node) &&
          node.declarationList.declarations.some(
            declaration => declaration.name.getText(ast) === name
          )
      )
      if (!statement) throw new Error(`Missing production function: ${name}`)
      return statement.getText(ast).replace(/^export\s+/, '')
    })
    .join('\n')
}
const production = ts.transpileModule(
  [
    extract(script, ['hideSysMenu']),
    extract(table, ['flattenPermissionRows', 'resetPermissionRows'])
  ].join('\n'),
  { compilerOptions: { target: ts.ScriptTarget.ES2022 } }
).outputText

// Synthetic tree only. Execute the production hiding and table projection functions.
export const fixtureScript = `(() => {
  const selectedRoleTypeCode = { value: 0 }
  const state = { tableData: [
    { id: '1', name: '工作台', leaf: true },
    { id: '7', name: '组织管理中心', children: [
      { id: '8', name: '用户管理', leaf: true },
      { id: '21', name: '同步管理', children: [
        { id: '22', name: '概览', leaf: true },
        { id: '23', name: '数据连接管理', leaf: true },
        { id: '24', name: '任务管理', leaf: true },
        { id: 'future-group', name: '深层目录', children: [
          { id: 'future-leaf', name: '深层菜单', leaf: true }
        ] }
      ] }
    ] },
    { id: 'tools', name: '工具箱', children: [
      { id: '13', name: '报告', leaf: true },
      { id: '62', name: '关联', leaf: true },
      { id: '63', name: '阈值', leaf: true },
      { id: 'other', name: '其他菜单', leaf: true, disabled: true }
    ] }
  ] }
  ${production}
  window.renderMenu = (typeCode) => {
    resetPermissionRows(state.tableData)
    selectedRoleTypeCode.value = typeCode
    if (typeCode < 9) hideSysMenu()
    const rows = flattenPermissionRows(state.tableData)
    document.body.replaceChildren()
    rows.forEach(row => {
      const element = document.createElement('div')
      element.textContent = row.name
      element.dataset.menuId = row.id
      document.body.append(element)
    })
    return rows.map(row => ({ id: row.id, disabled: row.disabled }))
  }
})()`
