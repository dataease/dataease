// Regenerate the model's native control dictionary from the editor's typed settings.
// Run after changing native chart properties, chart types, the material palette or canvas defaults.
import { createRequire } from 'node:module'
import { readFileSync, readdirSync, writeFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'

const local = path => fileURLToPath(new URL('../' + path, import.meta.url))
const frontend = 'core/core-frontend/'
const resources = 'sdk/api/api-base/src/main/resources/ai/'
const json = path => JSON.parse(readFileSync(local(resources + path), 'utf8'))
const frontendRequire = createRequire(local(frontend + 'package.json'))
const ts = frontendRequire('typescript')
const prettier = frontendRequire('prettier')
const modelFiles = ['chart', 'chart-attr', 'chart-style', 'chart-senior'].map(name =>
  local(frontend + 'src/models/chart/' + name + '.d.ts')
)
const program = ts.createProgram(modelFiles, {
  strictNullChecks: true,
  types: [],
  skipLibCheck: true
})
const checker = program.getTypeChecker()
const defaults = json('visualization-native-defaults.json')
const original = json('visual-edit-fields.json').fields
const seen = new Set(original.map(field => field.scope + field.path))
const fields = []
const chart = 'canvasViewInfo'
const page = 'canvasStyleData'
const enumOf = (...options) => ({ kind: 'enum', options })
const integer = (min, max) => ({ kind: 'integer', min, max })
function add(scope, path, group, description, constraints) {
  if (seen.has(scope + path)) return
  seen.add(scope + path)
  const field = { scope, path, group, description, ...constraints }
  if (scope === chart) field.componentTypes = ['UserView']
  fields.push(field)
}

const registryFile = program.getSourceFile(modelFiles[0])
function nativeType(name) {
  const symbol = checker.resolveName(name, registryFile, ts.SymbolFlags.Type, false)
  if (!symbol) throw new Error('Missing editor type ' + name)
  return checker.getDeclaredTypeOfSymbol(symbol)
}

const summaries = enumOf(
  'sum',
  'avg',
  'min',
  'max',
  'count',
  'count_distinct',
  'stddev_pop',
  'var_pop'
)
const globalFormatter = enumOf('auto', 'value', 'percent')
const styleRanges = {
  decimalCount: integer(0, 20),
  alpha: integer(0, 100),
  subAlpha: integer(0, 100),
  tablePageSize: integer(1, 1000000)
}
const primitive = type => {
  if (type.flags & ts.TypeFlags.BooleanLike) return { kind: 'boolean' }
  if (type.flags & ts.TypeFlags.StringLike) return { kind: 'string' }
  if (type.flags & ts.TypeFlags.NumberLike) return { kind: 'number' }
  if (type.isUnion() && type.types.every(t => t.isStringLiteral())) {
    return enumOf(...type.types.map(t => t.value))
  }
  return null
}

// Dataset bindings are handled through the authorized dataset catalog. The editable visual
// schema never includes raw records, SQL, field definitions or internal identifiers.
const reference =
  /^(id|data|field|dynamicField|dynamicMinField|dynamicMaxField|nameField|fieldShortName|dataeaseName|groupType|axisType|optionLabel|optionShowName|originName|areaMapping|customSort|totalSortField|seriesField|html|script|calculation|sql|systemVariable)$/i
const reserved = key => reference.test(key) || /(?:Id|Ids|Fields|FieldName)$/.test(key)
const descriptionOf = symbol =>
  ts.displayPartsToString(symbol.getDocumentationComment(checker)).split('\n')[0].slice(0, 130)
// Literal bounds from input-number and slider controls take precedence over inferred bounds.
// Dynamic bounds remain the responsibility of the native renderer and its chart-specific panel.
const formRoots = {
  basicStyleForm: ['customAttr/basicStyle'],
  titleForm: ['customStyle/text'],
  labelForm: ['customAttr/label'],
  tooltipForm: ['customAttr/tooltip'],
  axisForm: ['customStyle/xAxis', 'customStyle/yAxis', 'customStyle/yAxisExt'],
  indicatorValueForm: ['customAttr/indicator'],
  indicatorNameForm: ['customAttr/indicatorName'],
  tableCellForm: ['customAttr/tableCell'],
  tableHeaderForm: ['customAttr/tableHeader'],
  tableTotalForm: ['customAttr/tableTotal'],
  legendForm: ['customStyle/legend'],
  quadrantForm: ['customAttr/quadrant']
}
const numericBounds = new Map()
const selectors = local(frontend + 'src/views/chart/components/editor/editor-style/components')
for (const file of readdirSync(selectors).filter(f => f.endsWith('.vue'))) {
  const content = readFileSync(selectors + '/' + file, 'utf8')
  for (const [tag] of content.matchAll(
    /<el-(?:input-number|slider)\b(?:[^"'<>]|"[^"]*"|'[^']*')*>/g
  )) {
    const binding = tag.match(/v-model(?:\.number)?="state\.(\w+)\.([a-zA-Z.]+)"/)
    if (!binding) continue
    for (const root of formRoots[binding[1]] || []) {
      const path = '/' + root + '/' + binding[2].replaceAll('.', '/')
      const bounds = numericBounds.get(path) || []
      const min = tag.match(/\s:min="(-?\d+(?:\.\d+)?)"/)
      const max = tag.match(/\s:max="(-?\d+(?:\.\d+)?)"/)
      bounds.push({
        min: min ? Number(min[1]) : undefined,
        max: max ? Number(max[1]) : undefined
      })
      numericBounds.set(path, bounds)
    }
  }
}
function constraint(path, base) {
  const key = path.split('/').pop()
  if (path.startsWith('/senior/assistLineCfg/assistLine/*/')) {
    if (key === 'summary') return enumOf('avg', 'min', 'max', 'last_item')
    if (key === 'lineType') return enumOf('solid', 'dashed', 'dotted')
  }
  if (path.startsWith('/senior/threshold/') && key === 'term') {
    return enumOf(
      'eq',
      'not_eq',
      'gt',
      'ge',
      'lt',
      'le',
      'between',
      'like',
      'not like',
      'null',
      'not_null',
      'default'
    )
  }
  if (key === 'summary') return summaries
  if (key === 'type' && /formatter/i.test(path)) return globalFormatter
  if (/url$|^customIcon$/i.test(key)) return { kind: 'asset' }
  if (base.kind === 'string' && /(?:color|Bg|Background|Fill)$/i.test(key)) return { kind: 'color' }
  const result = { ...(styleRanges[key] || base) }
  const bounds = numericBounds.get(path)
  if (bounds && (result.kind === 'number' || result.kind === 'integer')) {
    if (bounds.every(b => b.min !== undefined)) result.min = Math.min(...bounds.map(b => b.min))
    if (bounds.every(b => b.max !== undefined)) result.max = Math.max(...bounds.map(b => b.max))
  }
  return result
}
function properties(type, path, group, ancestors = []) {
  if (ancestors.includes(type) || ancestors.length > 10) return
  for (const member of type.getProperties()) {
    const key = member.name
    if (!/^[a-z][a-z0-9]+$/i.test(key) || reserved(key)) continue
    if (key === 'name' && (path.includes('/*') || /series|formatter/i.test(path))) continue
    const propPath = path + '/' + key
    if (
      propPath.startsWith('/customAttr/basicStyle/seriesColor/') ||
      propPath.startsWith('/customAttr/basicStyle/subSeriesColor/')
    )
      continue
    const declaration = member.valueDeclaration || member.declarations?.[0]
    if (!declaration) continue
    let prop = checker.getNonNullableType(checker.getTypeOfSymbolAtLocation(member, declaration))
    let target = propPath
    let leaf = primitive(prop)
    if (checker.isArrayType(prop)) {
      prop = checker.getTypeArguments(prop)[0]
      const item = primitive(prop)
      if (item) {
        if (item.kind === 'number') leaf = { kind: 'numbers' }
        else if (item.kind === 'string' && /colors$/i.test(key)) leaf = { kind: 'colors' }
        else if (item.kind === 'enum') leaf = { kind: 'strings', options: item.options }
        // Arbitrary string arrays may contain data values. Expose authored scalar options only.
      } else target += '/*'
      if (!leaf && item) continue
    }
    const section = group || key
    if (leaf) {
      if (
        /^\/customAttr\/tableTotal\/(?:row|col)\/calc(?:Sub)?Totals\/cfg\/\*\/aggregation$/.test(
          target
        )
      ) {
        // CUSTOM needs a validated expression and an authorized metric from the native formula dialog.
        add(
          chart,
          target,
          section,
          '聚合方式，自定义公式通过 /pivotFormulas 设置',
          enumOf('', 'NONE', 'MIN', 'MAX', 'AVG', 'SUM')
        )
      } else {
        add(chart, target, section, descriptionOf(member) || key, constraint(target, leaf))
      }
    } else if (prop.flags & ts.TypeFlags.Object && !checker.isTupleType(prop)) {
      properties(prop, target, section, [...ancestors, type])
    } else if (
      prop.isUnion() &&
      prop.types.every(t => t.flags & (ts.TypeFlags.StringLike | ts.TypeFlags.NumberLike))
    ) {
      add(chart, target, section, descriptionOf(member) || key, {
        kind: 'stringOrNumber'
      })
    }
  }
}
for (const [property, type] of Object.entries({
  customAttr: 'ChartAttr',
  customStyle: 'ChartStyle',
  senior: 'ChartSenior'
})) {
  properties(nativeType(type), '/' + property)
}

function registeredArray(path, name) {
  const source = ts.createSourceFile(
    path,
    readFileSync(local(frontend + path), 'utf8'),
    ts.ScriptTarget.Latest
  )
  const declaration = source.statements
    .filter(ts.isVariableStatement)
    .flatMap((statement) => [...statement.declarationList.declarations])
    .find((item) => item.name.text === name)
  if (!declaration || !ts.isArrayLiteralExpression(declaration.initializer))
    throw new Error('Cannot read native registry ' + name)
  return declaration.initializer.elements
}
const property = (object, name) =>
  object.properties.find((item) => item.name?.text === name)?.initializer
const chartTypes = registeredArray('src/views/chart/components/editor/util/chart.ts', 'CHART_TYPE_CONFIGS')
  .filter(group => property(group, 'display')?.text !== 'hidden')
  .flatMap(group => property(group, 'details').elements.map(item => property(item, 'value').text))
if (!chartTypes.includes('line') || !chartTypes.includes('table-info'))
  throw new Error('Cannot read the native chart type picker')
add(
  chart,
  '/type',
  'chartType',
  '图表类型，使用原生图表选择器切换。line 为基础折线图，bar 为柱状图，table-info 为明细表。',
  enumOf(...chartTypes)
)
add(chart, '/title', 'title', '图表名称，与显示标题及图层名称联动。', {
  kind: 'string'
})
add(chart, '/tableId', 'bindings', '图表绑定的数据集，从授权候选中选择。', {
  kind: 'string'
})
const axes = [
  'xAxis',
  'xAxisExt',
  'yAxis',
  'yAxisExt',
  'extStack',
  'extBubble',
  'extColor',
  'extTooltip',
  'extLabel',
  'flowMapStartName',
  'flowMapEndName',
  'drillFields'
]
add(
  chart,
  '/customFilter',
  'bindings',
  '图表过滤树 {logic:and|or,items:[...]}。原节点用 {keep:[下标路径]}，新增条件为 {fieldId,term,value} 或 {fieldId,enumValue:[...]}, 分组为 {logic,items}，空 items 清空。',
  { kind: 'filterTree' }
)
add(chart, '/sortPriority', 'bindings', '多字段排序的优先顺序，填有排序的轴字段 ID。', {
  kind: 'fieldIds'
})
add(
  chart,
  '/senior/assistLineCfg/assistLine',
  'assistLineCfg',
  '保留辅助线用下标。固定线 {name,value,color,lineType,fontSize,yAxisType}，动态线用 field:"1"、当前指标轴 fieldId、summary(avg/min/max/last_item)，可设 followField，固定线可选 boundFieldId。',
  { kind: 'rows' }
)
for (const property of [
  'labelThreshold',
  'textLabelThreshold',
  'tableThreshold/*/conditions',
  'lineThreshold/*/conditions'
]) {
  add(
    chart,
    '/senior/threshold/' + property,
    'threshold',
    '保留项用原下标。新条件设置 term、value 或 min/max、color、backgroundColor。表格动态条件用 type:dynamic 和 dynamicField:{fieldId,summary}，区间用 dynamicMinField 和 dynamicMaxField，summary 为 value/avg/min/max。',
    { kind: 'rows' }
  )
}
for (const property of ['tableThreshold', 'lineThreshold']) {
  add(
    chart,
    '/senior/threshold/' + property,
    'bindings',
    '绑定字段的条件样式，保留已有分组用原下标，新增分组用 {fieldId,conditions:[{term,value,color}]}，引用该图表数据集的授权字段。',
    { kind: 'groupRows' }
  )
}
const dimensionEdit = readFileSync(
  local(frontend + 'src/views/chart/components/editor/drag-item/DimensionItem.vue'),
  'utf8'
)
const dateStyles = [
  ...new Set([...dimensionEdit.matchAll(/beforeDateStyle\('([\w]+)'\)/g)].map(m => m[1]))
]
for (const axis of axes) {
  const path = '/' + axis
  add(
    chart,
    path,
    'bindings',
    axis + ' 的有序字段列表；选择授权数据集中的字段，可清空、增加、移除或重排。',
    { kind: 'fieldIds' }
  )
  const group = 'fields-' + axis
  for (const [key, info, setting] of [
    ['summary', '聚合', summaries],
    ['chartShowName', '字段显示名称', { kind: 'string' }],
    ['sort', '排序', enumOf('none', 'asc', 'desc', 'custom_sort')],
    ['hide', '隐藏字段', { kind: 'boolean' }],
    ['dateStyle', '日期粒度', enumOf(...dateStyles)],
    ['datePattern', '日期格式', enumOf('date_sub', 'date_split')],
    ['chartType', '组合图中该指标的图形', enumOf('bar', 'line', 'area')]
  ])
    add(chart, path + '/*/' + key, group, info, setting)
  properties(nativeType('BaseFormatter'), path + '/*/formatterCfg', group)
}

add(
  'dvInfo',
  '/selfWatermarkStatus',
  'watermark',
  '资源水印显示开关，仅在全局水印启用且允许为单个资源自定义时出现。',
  { kind: 'boolean' }
)
add('dvInfo', '/name', 'resourceName', '当前仪表板或大屏的资源名称，1 至 64 个字符。', {
  kind: 'resourceName'
})
add(
  page,
  '/subjectTemplate',
  'themes',
  '选用当前仪表板主题模板。读取 subjectTemplates 后传 t 别名，由编辑器按所选模板重设整页及已有组件的原生样式。',
  { kind: 'subjectTemplate', canvasTypes: ['dashboard'] }
)
add(
  page,
  '/outerParams',
  'outerParams',
  '外部参数单独提案 {enabled?,edits?:[{existing?,name?,enabled?,required?,useDefault?,defaultValue?:[],targets?,removeTargets?,remove?}]}。existing 为原参数名，新增给 name(2-25 字)，删除用 existing+remove:true。增改目标用 {chart,field} 或 {filter,condition:条件下标,mode:self|filter}，解除目标用 {chart} 或 {filter}。',
  { kind: 'outerParams' }
)
const pageControls = {
  refreshBrowserEnable: ['整页定时刷新', { kind: 'boolean' }],
  refreshBrowserTime: ['整页刷新间隔', integer(1, 3600)],
  refreshBrowserUnit: ['整页刷新单位', enumOf('minute', 'second')],
  refreshViewEnable: ['图表定时刷新', { kind: 'boolean' }],
  refreshUnit: ['图表刷新单位', enumOf('minute', 'second')],
  refreshTime: ['图表刷新间隔', integer(1, 3600)],
  refreshViewLoading: ['刷新时显示加载状态', { kind: 'boolean' }],
  enableSvgRenderer: ['使用 SVG 渲染图表', { kind: 'boolean' }],
  popupAvailable: ['启用弹窗区域', { kind: 'boolean' }],
  popupButtonAvailable: ['弹窗按钮', { kind: 'boolean' }],
  suspensionButtonAvailable: ['悬浮按钮', { kind: 'boolean' }],
  suspensionViewButtonAvailable: ['图表悬浮操作', { kind: 'boolean' }],
  dialogBackgroundColor: ['弹窗背景颜色', { kind: 'color' }],
  dialogButton: ['弹窗按钮颜色', { kind: 'color' }],
  background: ['画布背景图片', { kind: 'asset' }],
  fontFamily: ['整页字体', { kind: 'string' }],
  'dashboard/themeColor': ['原生明暗主题和页面默认样式', enumOf('light', 'dark')],
  'dashboard/resultMode': ['整页取数模式', enumOf('all', 'custom')],
  'dashboard/resultCount': ['整页自定义结果行数', integer(1, 10000)],
  'mobileSetting/customSetting': ['自定义移动端背景', { kind: 'boolean' }],
  'mobileSetting/backgroundColorSelect': ['启用移动背景色', { kind: 'boolean' }],
  'mobileSetting/backgroundImageEnable': ['启用移动背景图片', { kind: 'boolean' }],
  'mobileSetting/color': ['移动端背景色', { kind: 'color' }],
  'mobileSetting/background': ['移动端背景图片', { kind: 'asset' }]
}
for (const [name, [description, limits]] of Object.entries(pageControls)) {
  add(
    page,
    '/' + name,
    name.startsWith('refresh') ? 'refresh' : 'pageSettings',
    description,
    limits
  )
}
for (const field of ['refreshViewEnable', 'refreshTime', 'refreshUnit']) {
  add(chart, '/' + field, 'refresh', ...pageControls[field])
}
add(chart, '/resultMode', 'queryOptions', '取数模式', enumOf('all', 'custom'))
add(chart, '/resultCount', 'queryOptions', '自定义取数行数', integer(1, 1000000))

function pageDefaults(path, value, group) {
  for (const [key, v] of Object.entries(value)) {
    const p = path + '/' + key
    if (reserved(key)) continue
    if (v && typeof v === 'object' && !Array.isArray(v)) {
      pageDefaults(p, v, group)
    } else if (['boolean', 'number', 'string'].includes(typeof v)) {
      const base = /Image$/i.test(key) ? { kind: 'asset' } : { kind: typeof v }
      add(page, p, group, '页面默认 ' + group + ' ' + key, constraint(p, base))
    }
  }
}
for (const [key, value] of Object.entries(defaults.canvases.dashboard.component)) {
  pageDefaults('/component/' + key, value, key)
}

// Mobile editing stores full native style sections as overrides. Derived keys use the same
// value contracts as their desktop controls and remain invalid for large-screen canvases.
for (const axis of [
  'xAxis',
  'xAxisExt',
  'extStack',
  'extBubble',
  'extColor',
  'flowMapStartName',
  'flowMapEndName',
  'drillFields'
]) {
  add(
    chart,
    '/' + axis + '/*/customSort',
    'fields-' + axis,
    '自定义枚举排序，按用户给出的值顺序保存并启用自定义排序。',
    { kind: 'orderValues' }
  )
}
add(
  chart,
  '/customStyle/legend/customSort',
  'legend',
  '图例自定义显示顺序，使用用户指定的枚举值。',
  { kind: 'orderValues' }
)
for (const field of [...original, ...fields, ...json('visual-component-controls.json').fields]) {
  const [, section, ...tail] = field.path.split('/')
  const mirror =
    field.scope === chart
      ? { customStyle: 'customStyleMobile', customAttr: 'customAttrMobile' }
      : field.scope === 'componentData'
      ? {
          style: 'mStyle',
          commonBackground: 'mCommonBackground',
          events: 'mEvents'
        }
      : {}
  if (
    !mirror[section] ||
    field.canvasTypes?.includes('dashboard') === false ||
    ['rows', 'groupRows'].includes(field.kind)
  )
    continue
  if (section === 'style' && ['width', 'height', 'left', 'top', 'rotate'].includes(tail[0]))
    continue
  const path = '/' + [mirror[section], ...tail].join('/')
  if (seen.has(field.scope + path)) continue
  seen.add(field.scope + path)
  fields.push({
    ...field,
    path,
    canvasTypes: ['dashboard'],
    group: 'mobile-' + field.group,
    description: '移动端独立设计：' + field.description
  })
}

const target = local(resources + 'visual-edit-controls.json')
writeFileSync(target, await prettier.format(JSON.stringify({ fields }), { parser: 'json' }))
console.log('Generated ' + fields.length + ' native chart and canvas controls')

const palette = registeredArray('src/custom-component/common/ComponentConfig.ts', 'CANVAS_MATERIAL')
const materials = Object.fromEntries(
  palette.map((group) => {
    const category = property(group, 'category').text
    const options = property(group, 'details').elements.map(
      (option) => property(option, 'value').text
    )
    if (
      !category ||
      !options.length ||
      options.some((option) => !option) ||
      new Set(options).size !== options.length
    )
      throw new Error('Invalid native material palette: ' + category)
    return [category, options]
  })
)
writeFileSync(
  local(resources + 'visual-insertion-materials.json'),
  await prettier.format(JSON.stringify(materials), { parser: 'json' })
)
