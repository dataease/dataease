import type { ViewSpec } from './barUtil'

// Apply to one descending, single-measure ranking. Background intervals do not
// handle pointer events. Their common end anchors the original formatted labels.
export function rankBands(options: ViewSpec, chart: Chart, accent: string, track: string, top = 2) {
  const data = options.data
  const bar = options.children?.[0]
  if (
    !bar?.style ||
    !bar.axis ||
    !bar.scale?.color ||
    !bar.scale.y ||
    !Array.isArray(data) ||
    data.length < 2 ||
    (data.length === 2 && top >= 2) ||
    data.length > 20 ||
    !/^#[a-f0-9]{6}$/i.test(accent) ||
    !/^#[a-f0-9]{6}$/i.test(track) ||
    chart.yAxis?.length !== 1 ||
    !Number.isInteger(top) ||
    top < 0 ||
    top > 20 ||
    !['desc', 'none'].includes(chart.yAxis[0].sort ?? 'none') ||
    chart.xAxis?.length !== 1 ||
    (chart.xAxis[0].sort ?? 'none') !== 'none' ||
    chart.xAxis[0].deType === 1 ||
    chart.xAxisExt?.length ||
    chart.extStack?.length ||
    options.children.length !== 1 ||
    bar.style.fill ||
    typeof bar.style.stroke === 'function'
  )
    return options
  const values = data.map(row => (row.value == null ? NaN : Number(row.value)))
  const max = values[0]
  if (!max || values.some((n, i) => !Number.isFinite(n) || n < 0 || (i && n > values[i - 1])))
    return options
  const label = bar.labels?.[0]
  // A source may already be sorted. Only decorate the actual descending result,
  // never change query order here. Give equal values at the cutoff the same color.
  const cutoff = values[Math.min(top, values.length) - 1] ?? Infinity
  const warm = (row: { value: number }) => Number(row.value) >= cutoff && Number(row.value) > 0
  const colors = bar.scale.color.range
  if (!colors?.[0] || !label || label.position !== 'right' || bar.scale.y.domain) return options
  // A per-category palette from visual review is not a single series color.
  const bodyColor = (value: number) => {
    if (colors.length !== values.length) return colors[0]
    return colors[values.indexOf(value)] ?? colors[0]
  }
  const size = bar.axis.x?.labelFontSize || 12
  const container =
    typeof chart.container === 'string'
      ? document.getElementById(chart.container)
      : (chart.container as HTMLElement)
  // exceedAdjust would otherwise push a long currency or unit label back
  // onto its own bar. Measure the native, already formatted value per row.
  const labelGap = 12
  const context = container?.ownerDocument?.createElement('canvas').getContext('2d')
  if (context) {
    let longest = 0
    for (const row of data) {
      const text =
        typeof label.formatter === 'function' ? label.formatter(row.value, row) : row.value
      const fontSize = typeof label.fontSize === 'function' ? label.fontSize(row) : label.fontSize
      context.font = `600 ${Number(fontSize) || 12}px Arial, sans-serif`
      longest = Math.max(longest, context.measureText(String(text ?? '')).width)
    }
    const padding = Math.max(Number(options.paddingRight) || 0, Math.ceil(longest) + labelGap + 4)
    if (container.clientWidth && padding >= container.clientWidth / 2) return options
    options.paddingRight = padding
  }
  const rowSize = Math.floor(((container?.clientHeight || 0) - 18) / data.length)
  // Prefer one legible line per category to G2 silently skipping alternate labels.
  if (bar.axis.x && rowSize >= 12) {
    Object.assign(bar.axis.x, {
      labelAutoHide: false,
      labelSpacing: 10,
      labelFontSize: Math.min(size, rowSize - 2)
    })
  }
  const rest = label.fill
  const radius = bar.style.radius || 0
  const plate = {
    type: 'interval',
    coordinate: bar.coordinate,
    encode: { x: bar.encode.x, y: () => max },
    transform: bar.transform,
    style: { fill: track, radius, pointerEvents: 'none' },
    tooltip: false,
    labels: [
      {
        ...label,
        fill: (row: { value: number }) =>
          warm(row) ? accent : typeof rest === 'function' ? rest(row) : rest,
        fontWeight: 600,
        dx: labelGap
      }
    ]
  }
  bar.scale.y.nice = false
  bar.style.fill = (row: { value: number }) => (warm(row) ? accent : bodyColor(Number(row.value)))
  bar.labels = []
  options.children.unshift(plate)
  return options
}
