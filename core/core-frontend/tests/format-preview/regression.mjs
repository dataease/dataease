// Run with node --test tests/format-preview/regression.mjs
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { test } from 'node:test'
import { runInNewContext } from 'node:vm'
import { transformSync } from 'esbuild'
import * as formatter from 'sql-formatter'

const file = new URL(
  '../../src/views/visualized/data/dataset/form/formatPreview.ts',
  import.meta.url
)
const { code } = transformSync(readFileSync(file, 'utf8'), { loader: 'ts', format: 'cjs' })
function load(format = formatter.format) {
  const module = { exports: {} }
  runInNewContext(code, { module, require: () => ({ ...formatter, format }) })
  return module.exports.formatPreview
}
const formatPreview = load()

test('preserves whole DE_PARAM conditions, including parameters inside strings', () => {
  const blocks = [
    "$DE_PARAM{ region = substring('$[地区]',1,5) }",
    '$DE_PARAM{amount >= $[最低金额]}',
    "$DE_PARAM{owner_id = '$f2cde[账号]'}"
  ]
  const source = 'select region,sum(amount) from orders where ' + blocks.join(' and ')
  const result = formatPreview(source, 'sql', 'mysql')
  assert.match(result, /where\n/)
  assert.deepEqual(result.match(/\$DE_PARAM\{.*?\}/g), blocks)
  assert.equal(formatPreview(result, 'sql', 'mysql'), result)
})

test('preserves dialect-specific quoting, comment boundaries and repeated parameters', () => {
  const pg =
    "select payload #>> '{customer,name}', $$a  --  b$$ from orders where id=${编号} -- 忽略 ${注释}\nand parent_id=${编号}"
  const result = formatPreview(pg, 'sql', 'pg')
  assert.ok(result.includes("#>> '{customer,name}'"))
  assert.ok(result.includes('$$a  --  b$$'))
  assert.ok(result.includes('-- 忽略 ${注释}\n'))
  assert.equal(result.match(/\$\{编号\}/g).length, 2)
  const mysql = 'select a,b from t where region=$f2cde[销售区域] # 忽略 ${注释}\n and amount>=1'
  assert.ok(formatPreview(mysql, 'sql', 'mysql').includes('$f2cde[销售区域] # 忽略 ${注释}\n'))
  const sql =
    "select [Order ID],[Sales  Amount] from [Sales Orders] where [Region]='$f2cde[销售区域]'"
  const mapped = formatPreview(sql, 'sql', 'sqlServer')
  assert.ok(mapped.includes('[Sales  Amount]'))
  assert.ok(mapped.includes("'$f2cde[销售区域]'"))
  for (const dialect of ['calcite', 'unknown']) {
    assert.match(formatPreview('select a,b from t', 'sql', dialect), /select\n  a,\n  b/)
  }
})

test('wraps long arithmetic expressions without splitting function names or arguments', () => {
  const input =
    "CASE WHEN [pay_status] = '取消' THEN 0 ELSE ROUND(GREATEST(0, CAST([unit_price] AS DOUBLE) * [qty] * COALESCE([discount], 1) - COALESCE([refund], 0)), 2) END"
  const result = formatPreview(input, 'formula')
  assert.equal(
    result,
    `CASE
  WHEN [pay_status] = '取消' THEN 0
  ELSE ROUND(
    GREATEST(
      0,
      CAST([unit_price] AS DOUBLE)
        * [qty]
        * COALESCE([discount], 1)
        - COALESCE([refund], 0)
    ),
    2
  )
END`
  )
  assert.equal(formatPreview(result, 'formula'), result)
})

test('keeps qualified fields, parameter IDs and quoted whitespace intact', () => {
  const input =
    "CASE WHEN [订单  日期]='O''Brien  甲' THEN [折扣 #207]*[折扣 #params_913] ELSE [客户［分组］ #103] END"
  const result = formatPreview(input, 'formula')
  assert.deepEqual(result.match(/\[.*?\]/g), input.match(/\[.*?\]/g))
  assert.match(result, /\n    THEN /)
  assert.ok(result.includes("'O''Brien  甲'"))
  const long = Array(150).fill('[销售金额测试字段]').join('+')
  assert.ok(formatPreview(long, 'formula').length > 2048)
})

test('returns no preview for incomplete references, ambiguous syntax and oversized drafts', () => {
  for (const sql of [
    'select * from t where $DE_PARAM{city =\n $[地区]}',
    'select * from t where $DE_PARAM{city = $[]}',
    'select * from t where id=${ }',
    'select * from t where city = $[地区]',
    "select 'unfinished",
    'select a /* unfinished',
    'select ' + '1,'.repeat(11000) + '2'
  ]) {
    assert.equal(formatPreview(sql, 'sql'), undefined)
  }
  for (const formula of [
    '',
    '[字段',
    '[ ]',
    '[成本\n #204]',
    'round([收入],2',
    'CASE WHEN [a] THEN 1',
    '('.repeat(70) + '1' + ')'.repeat(70)
  ]) {
    assert.equal(formatPreview(formula, 'formula'), undefined)
  }
})

test('refuses formatter output that changes a token or loses a protected boundary', () => {
  for (const [source, altered] of [
    ["select 'a  b'", "select 'a b'"],
    ['select 1 -- note\nfrom t', 'select 1 -- note from t'],
    ['select a >= 1', 'select a > = 1'],
    ['select * from t where $DE_PARAM{id=$[编号]}', 'select * from t where $DE_PARAM{id=$[名称]}']
  ]) {
    assert.equal(load(() => altered)(source, 'sql'), undefined)
  }
  assert.equal(
    load(() => {
      throw new Error('unrecognized')
    })('select 1', 'sql'),
    undefined
  )
})
