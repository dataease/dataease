const assert = require('node:assert/strict')
const { readFileSync } = require('node:fs')
const { join } = require('node:path')
const { test } = require('node:test')
const vm = require('node:vm')

const source = readFileSync(
  process.argv[2] ||
    join(__dirname, '../../src/views/chart/components/js/panel/charts/g2/relation/quadrant.ts'),
  'utf8'
)
const method = source.match(
  /  protected configBasicStyle\(chart: Chart, options: G2Spec\): G2Spec (\{[\s\S]*?\n  \})/
)
assert.ok(method, 'expected to locate Quadrant.configBasicStyle')
const configBasicStyle = vm.runInNewContext(`(chart, options) => ${method[1]}`, {
  parseJson: value => value,
  hexColorToRGBA: value => value,
  BUBBLE_SIZE_RANGE: [5, 30],
  // Only the point style and encoding are observed; dependencies do not render G2 here.
  defaultsDeep(target, ...sources) {
    for (const key of ['style', 'encode']) {
      target[key] = Object.assign({}, ...sources.map(source => source[key]).reverse(), target[key])
    }
  }
})

function pointOptions(colorAxis, lightness = [10, 90]) {
  const chart = {
    ...colorAxis,
    extBubble: [{ id: 'bubble-size' }],
    customAttr: { basicStyle: { alpha: 1, scatterSymbol: 'point' } },
    data: { data: lightness.map(value => ({ lightness: value })) }
  }
  const options = {
    children: [{}, {}, { encode: { x: 'value', y: 'extValue' } }],
    theme: { category10: [] }
  }
  return configBasicStyle(chart, options).children[2]
}

for (const [name, config] of [
  ['legacy configuration without extColor', {}],
  ['configuration after clearing extColor', { extColor: [] }]
]) {
  test(`${name} keeps the original bubble appearance`, () => {
    const { style } = pointOptions(config)
    assert.equal(style.fillOpacity, 0.8)
    assert.equal(style.lineWidth, 1)
  })
}

test('a bound metric retains lightness mapping and bubble-size encoding', () => {
  const { style, encode } = pointOptions({ extColor: [{ id: 'lightness' }] })
  assert.equal(style.lineWidth, 0.25)
  assert.equal(style.fillOpacity({ lightness: 10 }), 0.2)
  assert.equal(style.fillOpacity({ lightness: 90 }), 1)
  assert.equal(style.fillOpacity({ lightness: null }), 0.8)
  assert.equal(encode.x, 'value')
  assert.equal(encode.y, 'extValue')
  assert.equal(encode.size, 'popSize')
})

test('a bound metric without usable data keeps the bound stroke and falls back for fill', () => {
  const { style } = pointOptions({ extColor: [{ id: 'lightness' }] }, [null, ''])
  assert.equal(style.lineWidth, 0.25)
  assert.equal(style.fillOpacity, 0.8)
})
