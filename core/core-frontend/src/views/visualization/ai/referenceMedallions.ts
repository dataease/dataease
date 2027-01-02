import type { ReferenceBox } from '@/api/visualization/authoringTypes'

// Small circular KPI panels on a translucent gradient have no rectangular
// edges. Look for repeated complete contours, not isolated arcs (pie charts,
// logos) or the content inside them. Input is already reduced by the worker.
interface Circle {
  x: number
  y: number
  radius: number
  score: number
}

function contours(gray: Uint8Array, width: number, height: number) {
  const edge = Math.min(width, height)
  const rays = Array.from({ length: 36 }, (_, i) => [
    Math.cos((i * Math.PI) / 18),
    Math.sin((i * Math.PI) / 18)
  ])
  const list: Circle[] = []
  for (let radius = Math.max(16, Math.floor(edge * 0.058)); radius <= edge * 0.123; radius += 2) {
    const at = (r: number) => rays.map(([x, y]) => Math.round(x * r) + width * Math.round(y * r))
    const [a, b, c, d] = [at(radius - 3), at(radius - 1), at(radius + 1), at(radius + 3)]
    const margin = radius + 4
    for (let y = margin; y < height - margin; y += 3) {
      for (let x = margin; x < width - margin; x += 3) {
        const off = y * width + x
        let strikes = 0,
          contrast = 0
        for (let i = 0; i < rays.length; i++) {
          const l = gray[off + a[i]],
            k = gray[off + b[i]],
            q = gray[off + c[i]],
            t = gray[off + d[i]]
          const delta = Math.max(l, k, q, t) - Math.min(l, k, q, t)
          if (delta >= 26) strikes++
          contrast += Math.min(delta, 70)
          if (i === 9 && strikes < 5) break
        }
        const score = strikes + Math.round(contrast / 65)
        if (strikes >= 23 && score >= 51) list.push({ x, y, radius, score })
        // Busy textures do not provide independent panel boundaries.
        if (list.length > 2048) return []
      }
    }
  }
  const distinct: Circle[] = []
  for (const circle of list.sort((a, b) => b.score - a.score)) {
    if (
      distinct.every(
        other =>
          Math.hypot(other.x - circle.x, other.y - circle.y) > (circle.radius + other.radius) * 0.85
      )
    )
      distinct.push(circle)
    if (distinct.length >= 18) break
  }
  return distinct
}

// Require a raised centre and a pair of widely separated side circles of
// comparable size. The placement still needs two independent rails before
// it can influence the page. Return no clues for flat rows of charts.
export function medallions(gray: Uint8Array, width: number, height: number): ReferenceBox[] {
  if (width < 360 || height < 210) return []
  const found = contours(gray, width, height)
  for (const top of found) {
    if (Math.abs(top.x - width / 2) > width * 0.09 || top.y > height * 0.42) continue
    const peers = found.filter(
      c =>
        c.y > top.y + top.radius * 0.55 &&
        c.y < top.y + top.radius * 3.2 &&
        Math.abs(c.x - top.x) > top.radius * 2.3 &&
        Math.abs(c.x - top.x) < width * 0.28 &&
        Math.abs(c.radius - top.radius) < top.radius * 0.32
    )
    for (const left of peers.filter(c => c.x < top.x)) {
      const right = peers.find(
        c => c.x > top.x && Math.abs(c.x + left.x - 2 * top.x) < top.radius * 1.25
      )
      if (!right || top.score + left.score + right.score < 164) continue
      return [top, left, right].map(c => ({
        x: Math.round(((c.x - c.radius) * 1000) / width),
        y: Math.round(((c.y - c.radius) * 1000) / height),
        w: Math.floor((2 * c.radius * 1000) / width),
        h: Math.floor((2 * c.radius * 1000) / height),
        role: 'metric',
        type: 'medallion'
      }))
    }
  }
  return []
}
