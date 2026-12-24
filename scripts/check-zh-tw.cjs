// Run with Node.js, the frontend's TypeScript and ICU uconv (icu-devtools or icu4c).
// Only inspect static literals. Never run the locale modules or their imports.
const fs = require('node:fs')
const path = require('node:path')
const { execFileSync } = require('node:child_process')

const root = path.resolve(__dirname, '..')
const frontend = 'core/core-frontend'
const ts = require(require.resolve('typescript', { paths: [path.join(root, frontend)] }))
const read = file => fs.readFileSync(path.join(root, file), 'utf8')
const issues = []
const messages = []

function put(map, key, value, file, line) {
  const where = file + ':' + line + ' ' + key
  if (map.has(key)) issues.push(where + ' 重复键')
  map.set(key, { where, value })
}

function literals(file, name, parents = []) {
  if (parents.includes(file)) throw Error(file + ' 循环引用语言包')
  const source = ts.createSourceFile(file, read(file), ts.ScriptTarget.Latest, true)
  if (source.parseDiagnostics.length) throw Error(file + ' 语法错误')
  const result = new Map()
  const imports = new Map()
  for (const stmt of source.statements) {
    if (ts.isImportDeclaration(stmt) && stmt.importClause?.name && ts.isStringLiteral(stmt.moduleSpecifier)) {
      imports.set(stmt.importClause.name.text, stmt.moduleSpecifier.text)
    }
  }
  const visit = (node, key) => {
    if (ts.isStringLiteralLike(node)) {
      const line = source.getLineAndCharacterOfPosition(node.getStart()).line + 1
      put(result, key, node.text, file, line)
      return
    }
    if (ts.isIdentifier(node) && imports.has(node.text)) {
      const specifier = imports.get(node.text)
      if (!/^\.\/(?:[\w-]+\/)*[\w-]+(?:\.ts)?$/.test(specifier)) {
        throw Error(file + ' 请使用相对路径导入本地语言包 ' + key)
      }
      const target = path.join(path.dirname(file), specifier.endsWith('.ts') ? specifier : specifier + '.ts')
      for (const [child, row] of literals(target, undefined, [...parents, file])) {
        const fullKey = key ? key + '.' + child : child
        if (result.has(fullKey)) issues.push(row.where + ' 重复键 ' + fullKey)
        result.set(fullKey, row)
      }
      return
    }
    if (!ts.isObjectLiteralExpression(node)) throw Error(file + ' 非静态翻译 ' + key)
    for (const p of node.properties) {
      if (!ts.isPropertyAssignment(p) || p.name.text == null) {
        throw Error(file + ' 请显式声明翻译键 ' + key)
      }
      visit(p.initializer, key ? key + '.' + p.name.text : p.name.text)
    }
  }
  for (const stmt of source.statements) {
    if (ts.isExportAssignment(stmt) && !name) visit(stmt.expression, '')
    if (ts.isVariableStatement(stmt)) {
      for (const decl of stmt.declarationList.declarations) {
        if (decl.name.text === name) visit(decl.initializer, '')
      }
    }
    if (ts.isExpressionStatement(stmt) && ts.isCallExpression(stmt.expression) &&
        stmt.expression.expression.getText() === 'tinymce.addI18n') {
      visit(stmt.expression.arguments[1], '')
    }
  }
  if (!result.size) throw Error(file + ' 未找到语言包 ' + (name || ''))
  return result
}

function properties(file) {
  const entries = new Map()
  read(file).split(/\r?\n/).forEach((line, i) => {
    if (/^\s*([#!]|$)/.test(line)) return
    const pair = line.match(/^\s*([^\s=:]+)\s*[:=]\s*(.*)$/)
    if (!pair || /\\$/.test(line)) throw Error(file + ':' + (i + 1) + ' 不支持的属性格式')
    // Spring loads these files as Java properties without an explicit UTF-8 encoding.
    if (/[^\x00-\x7f]/.test(line)) issues.push(file + ':' + (i + 1) + ' 请使用 Unicode 转义')
    const value = pair[2].replace(/\\u([0-9a-f]{4})/gi, (_, hex) => String.fromCharCode(parseInt(hex, 16)))
    put(entries, pair[1], value, file, i + 1)
  })
  if (!entries.size) throw Error(file + ' 空语言包')
  return entries
}

function parameters(text) {
  const tokens = text.match(/@:[\w.]+|\{[\w.]+(?:,[^{}]+)?\}|%(?:\d+\$)?[.\d-]*[dsf]|<\/?[a-z]+\b[^<>]*>|\\n/gi) || []
  return tokens.sort().join(' ')
}

function check(cn, tw, vue = false) {
  for (const [key, original] of cn) {
    const row = tw.get(key)
    if (!row) {
      issues.push(original.where + ' 缺少繁体翻译')
      continue
    }
    if (original.value.trim() && !row.value.trim()) issues.push(row.where + ' 空译文')
    if (parameters(original.value) !== parameters(row.value)) issues.push(row.where + ' 占位符或标签不一致')
    if (vue && /\||@(?!:[\w.]+)/.test(row.value.replace(/\{'[^']*'\}/g, ''))) {
      issues.push(row.where + ' 检查 Vue I18n 的 | 和 @ 转义')
    }
  }
  for (const [key, row] of tw) {
    if (!cn.has(key)) issues.push(row.where + ' 无对应简体键')
    messages.push(row)
  }
}

const app = frontend + '/src/locales/'
const sheet = frontend + '/src/views/menu/spreadsheet/plugins/DataEaseToolbarUIPlugin/locales/'
const report = frontend + '/src/views/menu/system/report/deliveryLocale.ts'
const tiny = frontend + '/public/tinymce-dataease-private/langs/'
check(literals(app + 'zh-CN.ts'), literals(app + 'tw.ts'), true)
check(literals(sheet + 'zh-CN.ts', 'DataEaseToolbarUIZhCN'), literals(sheet + 'zh-TW.ts', 'DataEaseToolbarUIZhTW'))
check(literals(report, 'zh'), literals(report, 'tw'), true)
check(literals(tiny + 'zh_CN.js'), literals(tiny + 'zh_TW.js'))

// The public repository must work without checking out the optional submodule.
const modules = []
check(properties('core/core-backend/src/main/resources/i18n/core_zh_CN.properties'),
  properties('core/core-backend/src/main/resources/i18n/core_zh_TW.properties'))
const extensions = path.join(root, 'de-xpack')
if (fs.existsSync(extensions)) {
  for (const dir of fs.readdirSync(extensions, { withFileTypes: true })) {
    if (dir.isDirectory()) modules.push('de-xpack/' + dir.name)
  }
}
for (const mod of modules) {
  const dir = mod + '/src/main/resources/i18n/'
  if (!fs.existsSync(path.join(root, dir))) continue
  for (const file of fs.readdirSync(path.join(root, dir))) {
    if (!file.endsWith('_zh_CN.properties')) continue
    check(properties(dir + file), properties(dir + file.replace('_zh_CN.', '_zh_TW.')))
  }
}

// Compare individual characters to avoid phrase conversions. Only flag, never auto-convert.
const chars = [...new Set(messages.flatMap(({ value }) => value.match(/\p{Script=Han}/gu) || []))]
const uconv = process.env.UCONV ||
  ['/opt/homebrew/opt/icu4c/bin/uconv', '/usr/local/opt/icu4c/bin/uconv'].find(p => fs.existsSync(p)) || 'uconv'
const converted = execFileSync(uconv, ['-x', 'Simplified-Traditional'], {
  encoding: 'utf8', input: chars.join('\n')
}).split('\n')
if (converted.length !== chars.length) throw Error('ICU 字符比较失败')
const suspect = new Set(chars.filter((char, i) => char !== converted[i]))
// These are also common traditional forms (平台、里程、群組).
for (const char of '台里群') suspect.delete(char)
const terms = /建立試圖|圖顯示細|微軟雅黙|釘子掃碼|手作輸入|數據(?!機)|資料源|默認|設置|服務器|文件夾|鏈接|用戶(?!端)|登錄|賬號|自定義|儀錶板|插件|單元格|字段|導入|導出|獲取|點擊|刷新|菜單|支持|大屏/g
for (const { value, where } of messages) {
  const text = value.replace(/漏斗|北斗|推導出|引導出|引導入/g, '')
  const bad = [...new Set([...text].filter(c => suspect.has(c)).concat(text.match(terms) || []))]
  if (bad.length) issues.push(where + ' 请复核 ' + bad.join('、'))
}
console.log('zh-TW 共检查 ' + messages.length + ' 条，发现 ' + issues.length + ' 项')
if (issues.length) {
  console.error(issues.join('\n'))
  process.exitCode = 1
}
