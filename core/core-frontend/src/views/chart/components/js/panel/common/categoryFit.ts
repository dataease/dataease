// This lookup is derived from the values on the current axis, never stored
// in a chart. On refresh the distinguishing part of a name may have moved.
export function fitCategoryNames(values: unknown[], limit: number) {
  if (
    !Number.isInteger(limit) ||
    limit < 2 ||
    limit > 12 ||
    values.length > 10 ||
    !values.every((v): v is string => typeof v === 'string' && v.length > 0 && v.length <= 128)
  )
    return
  const names = Array.from(new Set(values))
  if (names.length < 2) return
  const split =
    typeof Intl.Segmenter === 'function'
      ? new Intl.Segmenter(undefined, { granularity: 'grapheme' })
      : undefined
  const parts = names.map(name =>
    split ? Array.from(split.segment(name), p => p.segment) : Array.from(name)
  )
  if (parts.every(label => label.length <= limit)) return

  // Prefer the start of each name. If several share a prefix, keep enough
  // of the end to tell them apart. Try a middle window for shared suffixes.
  function distinct(shorten: (label: string[]) => string) {
    const labels = parts.map((p, i) => (p.length > limit ? shorten(p) : names[i]))
    if (new Set(labels).size === names.length)
      return new Map(names.map((name, i) => [name, labels[i]]))
  }
  // Leave a gap between adjacent captions, including the ellipsis in the budget.
  const glyphs = Math.max(2, limit - 1)
  const prefix = distinct(p => p.slice(0, glyphs).join('') + '…')
  if (prefix) return prefix
  for (let end = 2; end <= glyphs; end++) {
    const both = distinct(p => p.slice(0, glyphs - end).join('') + '…' + p.slice(-end).join(''))
    if (both) return both
  }
  const width = glyphs - 1
  for (let start = 1; start + width < Math.max(...parts.map(p => p.length)); start++) {
    const middle = distinct(p => {
      const offset = Math.min(p.length - width, start)
      return '…' + p.slice(offset, offset + width).join('') + (offset + width < p.length ? '…' : '')
    })
    if (middle) return middle
  }
}
