import type {
  InspectionLayoutMember as Member,
  InspectionRect as Rect
} from './inspectionPeerLayout'

type Change = { member: Member; rect: Rect }
type Run = { members: Member[]; role: string; left: number; right: number }
const endX = ({ rect }: Member) => rect.x + rect.w
const endY = ({ rect }: Member) => rect.y + rect.h

// A row is delimited by the layer boundary, or by the next occupied column. A
// sidebar that starts higher, a filter, a decoration or a different role divides it.
function gridRows(layer: Member[], width: number, roleOf: (m: Member) => string | undefined) {
  const rows: Run[] = []
  for (const top of new Set(layer.map(m => m.rect.y))) {
    const occupants = layer
      .filter(m => m.rect.y <= top && endY(m) > top)
      .sort((a, b) => a.rect.x - b.rect.x)
    if (occupants.some((m, i) => i > 0 && m.rect.x < endX(occupants[i - 1]))) continue
    for (let i = 0; i < occupants.length; ) {
      const first = occupants[i]
      const role = first.rect.y === top && roleOf(first)
      if (!role) {
        i++
        continue
      }
      let last = i + 1
      while (
        last < occupants.length &&
        occupants[last].rect.y === top &&
        roleOf(occupants[last]) === role
      )
        last++
      rows.push({
        members: occupants.slice(i, last),
        role,
        left: i ? endX(occupants[i - 1]) : 1,
        right: occupants[last]?.rect.x ?? width + 1
      })
      i = last
    }
  }
  return rows
}

function columnGaps(members: Member[]) {
  return members.slice(1).map((m, i) => m.rect.x - endX(members[i]))
}

// A column that separates the same two tracks on nearby rows is an intentional gutter,
// even when a wide chart and a narrow chart sit on its two sides.
function repeatedColumnGutters(rows: Run[]) {
  const preserved = new Map<Member, Member>()
  const tracks = new Map<string, { left: Member; right: Member }[]>()
  for (const { members } of rows) {
    const gaps = columnGaps(members)
    for (const [i, gap] of gaps.entries()) {
      if (gap <= 0) continue
      const left = members[i],
        right = members[i + 1]
      if (gaps.filter(g => g === gap).length > 1) preserved.set(left, right)
      const track = [endX(left), right.rect.x].join(':')
      const peers = tracks.get(track) || []
      for (const prior of peers) {
        const separation = Math.max(
          left.rect.y - Math.max(endY(prior.left), endY(prior.right)),
          prior.left.rect.y - Math.max(endY(left), endY(right))
        )
        if (separation >= 0 && separation <= 2 * Math.min(left.rect.h, prior.left.rect.h)) {
          preserved.set(prior.left, prior.right)
          preserved.set(left, right)
        }
      }
      peers.push({ left, right })
      tracks.set(track, peers)
    }
  }
  return preserved
}

function matchingRow(row: Run, rows: Run[], left: number, right: number, maxDistance = Infinity) {
  const top = row.members[0].rect.y
  const bottom = Math.max(...row.members.map(endY))
  let distance = Infinity
  let best: Run | undefined
  for (const other of rows) {
    const peers = other.members
    if (
      other === row ||
      other.role !== row.role ||
      peers.length !== row.members.length ||
      peers[0].rect.x !== left ||
      endX(peers.at(-1)!) !== right
    )
      continue
    const gap = Math.max(top - Math.max(...peers.map(endY)), peers[0].rect.y - bottom)
    const spacings = columnGaps(peers)
    if (
      gap < 0 ||
      gap >= distance ||
      gap > maxDistance ||
      gap > 2 * (bottom - top) ||
      new Set(spacings).size > 1 ||
      spacings.some(n => n > 2)
    )
      continue
    // A balanced, completed row provides evidence for restructuring a different row.
    const widths = peers.map(m => m.rect.w)
    if (Math.max(...widths) > Math.min(...widths) * 1.4) continue
    best = other
    distance = gap
  }
  return best
}

function fittedWidths(total: number, members: Member[], even: boolean) {
  const original = members.reduce((sum, m) => sum + m.rect.w, 0)
  let weight = 0
  let assigned = 0
  return members.map(m => {
    weight += even ? 1 : m.rect.w
    const boundary = Math.round((total * weight) / (even ? members.length : original))
    const size = boundary - assigned
    assigned = boundary
    return size
  })
}

/** Cover proven holes inside the occupied dashboard, in native (one-based) grid cells.
 * The native pixel gutter is part of the renderer and is never added to a grid rectangle. */
export function inspectGridCoverage(
  layer: Member[],
  width: number,
  roleOf: (m: Member) => string | undefined,
  writable: (m: Member) => boolean,
  offer: (changes: Change[], references: Member[]) => boolean,
  sameMetricCardType?: (members: Member[]) => boolean
) {
  const rows = gridRows(layer, width, roleOf)
  const preserved = repeatedColumnGutters(rows)
  for (const row of rows) {
    const { members, role } = row
    const first = members[0],
      last = members.at(-1)!
    const leftGap = first.rect.x - row.left,
      rightGap = row.right - endX(last)
    const narrow = Math.max(1, Math.floor(Math.min(...members.map(m => m.rect.w)) / 6))
    // A larger one-sided vacancy needs a completed, immediately adjacent peer row.
    // Retain symmetrical margins, narrow sections and space beside an isolated card.
    const widths = members.map(m => m.rect.w)
    const adjacent =
      members.length > 1 &&
      Math.max(...widths) <= Math.min(...widths) * 1.4 &&
      Math.max(leftGap, rightGap) > narrow &&
      endX(last) - first.rect.x >= (row.right - row.left) / 2
        ? matchingRow(row, rows, row.left, row.right, 1)
        : undefined
    const left = rightGap === 0 && (leftGap <= narrow || adjacent) ? row.left : first.rect.x
    const right = leftGap === 0 && (rightGap <= narrow || adjacent) ? row.right : endX(last)
    if (members.length === 1) {
      // A solitary narrow card may be intentionally offset. A nearly full-width chart
      // can use a completed row next to it as evidence for the missing outer cell.
      if (
        (left === first.rect.x && right === endX(first)) ||
        left !== 1 ||
        right !== width + 1 ||
        right - left - first.rect.w > 2 ||
        !writable(first)
      )
        continue
      const neighbor = rows.find(
        other =>
          other !== row &&
          other.members[0].rect.x === left &&
          endX(other.members.at(-1)!) === right &&
          columnGaps(other.members).every(gap => gap === 0) &&
          (other.members[0].rect.y === endY(first) ||
            other.members.every(m => endY(m) === first.rect.y))
      )
      if (neighbor)
        offer(
          [{ member: first, rect: { ...first.rect, x: left, w: right - left } }],
          neighbor.members
        )
      continue
    }
    const gaps = columnGaps(members)
    const ref =
      adjacent && (leftGap === 0 || rightGap === 0) ? adjacent : matchingRow(row, rows, left, right)
    // A repeated intentional gutter (in this or a parallel row) is a design choice.
    const gutters = gaps.filter((_, i) => preserved.get(members[i]) === members[i + 1])
    const gutter = ref ? columnGaps(ref.members)[0] : gutters.length ? Math.min(...gutters) : 0
    const desiredGaps = gaps.map((gap, i) =>
      preserved.get(members[i]) === members[i + 1] ? gap : Math.min(gap, gutter)
    )
    const fillX =
      left < first.rect.x || right > endX(last) || gaps.some((g, i) => g > desiredGaps[i])
    const heights = members.map(m => m.rect.h)
    const height = Math.max(...heights)
    // For a shortfall at the bottom of one card, use the bottom of its adjacent peer.
    const fillY =
      height > Math.min(...heights) &&
      height - Math.min(...heights) <= Math.max(1, Math.floor(Math.min(...heights) / 4))
    if (!fillX && !fillY) continue
    const allWritable = members.every(writable)
    const even =
      role === 'quota' &&
      (sameMetricCardType
        ? allWritable && sameMetricCardType(members)
        : Math.max(...widths) <= Math.min(...widths) * 1.4)
    const useReference =
      fillX && ref && allWritable && columnGaps(ref.members).every((g, i) => g === desiredGaps[i])
    for (let i = 0; i < members.length; ) {
      if (!writable(members[i])) {
        i++
        continue
      }
      let stop = i + 1
      while (stop < members.length && writable(members[stop])) stop++
      const group = members.slice(i, stop)
      let x = i ? endX(members[i - 1]) + desiredGaps[i - 1] : left
      const end = stop < members.length ? members[stop].rect.x - desiredGaps[stop - 1] : right
      const available = end - x - desiredGaps.slice(i, stop - 1).reduce((sum, g) => sum + g, 0)
      const fitted = fittedWidths(available, group, even)
      const changes = group.map((member, offset) => {
        const rect = { ...member.rect }
        if (fillX) {
          rect.x = useReference ? ref.members[i + offset].rect.x : x
          rect.w = useReference ? ref.members[i + offset].rect.w : fitted[offset]
          x += rect.w + (desiredGaps[i + offset] || 0)
        }
        if (fillY) rect.h = height
        return { member, rect }
      })
      const references = useReference ? ref.members : members
      let accepted = offer(changes, references)
      if (!accepted && fillX && fillY) {
        // A lower component can obstruct height alignment while horizontal filling is safe.
        accepted = offer(
          changes.map(({ member, rect }) => ({ member, rect: { ...rect, h: member.rect.h } })),
          references
        )
        if (!accepted)
          accepted = offer(
            changes.map(({ member }) => ({ member, rect: { ...member.rect, h: height } })),
            members
          )
      }
      if (!accepted && fillX) {
        // If a whole row cannot be rewritten (e.g. it exceeds a native proposal's
        // placement limit), fill narrow vacancies directly from their bordering card.
        group.forEach((member, offset) => {
          const at = i + offset
          const extraRight =
            at + 1 < members.length ? gaps[at] - desiredGaps[at] : right - endX(last)
          const extraLeft =
            at === 0 ? first.rect.x - left : at === i ? gaps[at - 1] - desiredGaps[at - 1] : 0
          if (
            extraLeft < 0 ||
            extraRight < 0 ||
            extraLeft + extraRight === 0 ||
            Math.max(extraLeft, extraRight) > narrow
          )
            return
          offer(
            [
              {
                member,
                rect: {
                  ...member.rect,
                  x: member.rect.x - extraLeft,
                  w: member.rect.w + extraLeft + extraRight
                }
              }
            ],
            members.slice(Math.max(0, at - 1), at + 2)
          )
        })
      }
      i = stop
    }
  }

  // Match the same column on consecutive rows. Fill short internal row gaps only;
  // neither blank space above the first row nor space after the last row is evidence.
  const columns = new Map<string, Member[]>()
  for (const member of layer) {
    const role = roleOf(member)
    if (!role) continue
    const key = [role, member.rect.x, member.rect.w].join(':')
    const column = columns.get(key) || []
    column.push(member)
    columns.set(key, column)
  }
  const seams = new Map<string, { changes: Change[]; references: Member[] }>()
  for (const column of columns.values()) {
    column.sort((a, b) => a.rect.y - b.rect.y)
    const gaps = column.slice(1).map((m, i) => m.rect.y - endY(column[i]))
    if (gaps.length > 1 && new Set(gaps).size === 1) continue
    for (const [i, gap] of gaps.entries()) {
      const above = column[i],
        below = column[i + 1]
      if (gap < 1 || gap > Math.max(1, Math.floor(Math.min(above.rect.h, below.rect.h) / 5)))
        continue
      const extendAbove = writable(above) && (above.rect.h <= below.rect.h || !writable(below))
      const member = extendAbove ? above : below
      if (!writable(member)) continue
      const rect = {
        ...member.rect,
        y: member.rect.y - (extendAbove ? 0 : gap),
        h: member.rect.h + gap
      }
      const key = [endY(above), below.rect.y].join(':')
      const seam = seams.get(key) || { changes: [], references: [] }
      seam.changes.push({ member, rect })
      seam.references.push(extendAbove ? below : above)
      seams.set(key, seam)
    }
  }
  for (const { changes, references } of seams.values()) {
    if (!offer(changes, references) && changes.length > 1)
      changes.forEach((change, i) => offer([change], [references[i]]))
  }
  return preserved
}
