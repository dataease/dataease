import type { LabelTransformComponent } from '@antv/g2/esm/runtime'

/**
 * 排布后适配标签文字，保留扇区数据与引导线起点
 */
export const CircularLabelOverflow: LabelTransformComponent<{ fullDisplay?: boolean }> =
  ({ fullDisplay = false } = {}) =>
  (labels, { layout }) => {
    const left = layout.x + (layout.marginLeft || 0) + (layout.paddingLeft || 0)
    const top = layout.y + (layout.marginTop || 0) + (layout.paddingTop || 0)
    const right = layout.x + layout.width - (layout.marginRight || 0) - (layout.paddingRight || 0)
    const bottom =
      layout.y + layout.height - (layout.marginBottom || 0) - (layout.paddingBottom || 0)
    const candidates = labels
      .map(label => {
        // G2 复用标签时会恢复 connector，但可能保留上一轮的透明度
        if (Number(label.style.opacity) === 0 && label.style.connector === true) {
          label.style.opacity = 1
        }
        if (Number(label.style.opacity) === 0) {
          label.style.visibility = 'hidden'
          label.style.connectorVisibility = 'hidden'
          label.children.forEach(child => {
            child.style.visibility = 'hidden'
          })
          return null
        }
        const text = label.querySelector('text')
        if (!text) return null
        const original = String(label.style.text ?? '')
        const isRight = label.style.textAlign !== 'end' && label.style.textAlign !== 'right'
        const available = isRight ? right - Number(label.style.x) : Number(label.style.x) - left
        const width = Math.max(1, Math.min(right - left, Math.max(36, available)))
        const measure = (value: string) => {
          label.style.text = value
          const bounds = text.getBounds()
          return bounds.max[0] - bounds.min[0]
        }
        const chars = Array.from(original.replace(/\n/g, ' '))
        const fit = (value: string) => {
          if (measure(value) <= width) return value
          const parts = Array.from(value)
          let low = 0
          let high = parts.length
          while (low < high) {
            const middle = Math.ceil((low + high) / 2)
            if (measure(parts.slice(0, middle).join('') + '...') <= width) low = middle
            else high = middle - 1
          }
          return parts.slice(0, low).join('') + '...'
        }
        const single = fit(chars.join(''))
        let first = ''
        while (chars.length && measure(first + chars[0]) <= width) first += chars.shift()
        const wrapped = chars.length ? first + '\n' + fit(chars.join('')) : first
        const place = (value: string) => {
          label.style.text = value
          const b = text.getBounds()
          const dx = Math.max(left, Math.min(b.min[0], right - (b.max[0] - b.min[0]))) - b.min[0]
          const dy = Math.max(top, Math.min(b.min[1], bottom - (b.max[1] - b.min[1]))) - b.min[1]
          // 文字移动时调整折点，避免折点越过文字侧端点造成反折
          const points = label.style.connectorPoints
          if (Array.isArray(points) && points.length) {
            const adjusted = points.map((point, index) =>
              index === 0 ? [point[0] - dx, point[1] - dy] : [...point]
            )
            if (adjusted.length > 1) {
              adjusted[0][0] = isRight
                ? Math.min(adjusted[0][0], adjusted[1][0])
                : Math.max(adjusted[0][0], adjusted[1][0])
            }
            label.style.connectorPoints = adjusted
          }
          label.style.x = Number(label.style.x) + dx
          label.style.y = Number(label.style.y) + dy
          return text.getBounds()
        }
        const bounds = place(wrapped)
        return { label, text, single, wrapped: wrapped.includes('\n'), place, bounds }
      })
      .filter(Boolean)
    const overlaps = (a, b) =>
      a.min[0] < b.max[0] + 2 &&
      a.max[0] + 2 > b.min[0] &&
      a.min[1] < b.max[1] + 2 &&
      a.max[1] + 2 > b.min[1]
    const fallback = candidates.filter(
      (candidate, index) =>
        candidate.wrapped &&
        candidates.some(
          (other, otherIndex) => index !== otherIndex && overlaps(candidate.bounds, other.bounds)
        )
    )
    fallback.forEach(candidate => candidate.place(candidate.single))
    const accepted = []
    candidates.forEach(candidate => {
      const bounds = candidate.text.getBounds()
      const hidden = !fullDisplay && accepted.some(other => overlaps(bounds, other))
      const visibility = hidden ? 'hidden' : 'visible'
      // Canvas 子图元不继承父级显隐，重绘时也必须能恢复引导线和背景
      candidate.label.style.visibility = visibility
      candidate.label.style.connectorVisibility = visibility
      candidate.label.children.forEach(child => {
        child.style.visibility = visibility
      })
      if (!hidden) accepted.push(bounds)
    })
    return labels
  }
