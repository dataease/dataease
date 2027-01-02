import type { AuthoringPlan, Ornament, PageMark } from '@/api/visualization/authoringTypes'
import { renderOrnaments } from '@/api/aiVisualization'
import type { VisualizationContext } from '@/views/common/ai-visualization/useVisualizationConversation'
import { materialBackground, reportPalette } from './creationAppearance'
import { colorHex, lightness, surfaceColor } from './referenceImage'
import type { NativeCanvasSnapshot } from './nativeCanvas'

type Draft = NativeCanvasSnapshot & { componentIds: Record<string, string> }
const layers: Partial<Record<PageMark, Ornament['layer']>> = {
  amount: 'kpi-amount',
  rate: 'kpi-rate',
  orders: 'kpi-orders',
  people: 'kpi-people',
  time: 'kpi-time',
  stock: 'kpi-stock',
  target: 'kpi-target',
  pulse: 'kpi-pulse'
}

// The renderer receives only an icon role, geometry and colours. Values, filters,
// titles and interactions stay in the editor's own chart layer.
export async function composeReadouts(
  page: Draft,
  plan: AuthoringPlan,
  ctx: VisualizationContext,
  signal: AbortSignal,
  grid?: { width: number; height: number }
) {
  const design = plan.design
  if (
    !design ||
    design.report ||
    design.pattern === 'plain' ||
    !design.intensity ||
    design.effects?.metrics === 'clean' ||
    plan.fontSize ||
    plan.charts.length < 2
  )
    return
  const dark = page.canvasStyleData.dashboard.themeColor === 'dark'
  const screen = ctx.canvasType === 'dataV'
  const tones = reportPalette(design, dark)
  const palette = tones?.colors.length
    ? [...tones.colors]
    : dark
    ? ['#39DCC6', '#49B6FF', '#FFB962', '#A6ABFF']
    : ['#087CBF', '#0A9C81', '#C6781C', '#6359C4']
  const ink = tones?.ink ?? (dark ? '#F4F9FF' : '#132D4D')
  const muted = tones?.secondary ?? (dark ? '#BED2E7' : '#425C78')
  const accent = colorHex(design.accent)
  if (accent && lightness(accent) > (dark ? 125 : 55) && lightness(accent) < (dark ? 235 : 178))
    palette[0] = accent
  const measures = plan.charts.filter(c => c.type === 'indicator' && !c.slot?.overlay)
  const jobs: { art: Ornament; apply: (url: string) => void }[] = []
  for (const [index, spec] of measures.entries()) {
    const id = page.componentIds[spec.key]
    const comp = page.componentData.find(c => c.id === id)
    const view = page.canvasViewInfo[id]
    if (!comp || view?.type !== 'indicator' || design.cardImages?.[spec.key]) continue
    const bg = comp.commonBackground
    const title = view.customStyle.text
    const number = view.customAttr.indicator
    if (!title?.show || !number?.show || bg.backgroundImageEnable) continue
    // A live number in the open area of a panoramic heading already has
    // a ground and foreground. Do not cover it with a second opaque card.
    if (screen && bg.backgroundColorSelect === false && design.effects?.block === 'panorama')
      continue
    const width = grid ? comp.sizeX * grid.width : comp.style.width
    const height = grid ? comp.sizeY * grid.height : comp.style.height
    if (!(width >= 205 && height >= 76 && width / height >= 1.5)) continue
    const layer = layers[design.marks[spec.key]] || 'kpi-pulse'
    const color = palette[index % palette.length]
    const padding = Math.max(11, Math.min(Math.round(width * 0.065), screen ? 32 : 24))
    const titleSize = Math.min(
      screen ? 20 : 16,
      Math.floor(height * 0.2),
      Math.floor((width * 0.7 - padding) / Math.max(1, spec.title.length))
    )
    if (titleSize < 12) continue
    const ground = dark ? '#102840' : '#FFFFFF'
    const base = surfaceColor(bg.backgroundColor, ground) || ground
    const valueSize = Math.max(
      20,
      Math.min(screen ? 48 : 36, Math.floor(height * 0.4), Math.floor(width * 0.115))
    )
    jobs.push({
      art: {
        layer,
        motif: dark ? 'circuit' : 'soft',
        colors: [base, color, color],
        aspect: Math.min(1200, Math.round((width * 100) / height))
      },
      apply: url => {
        Object.assign(bg, materialBackground(url), {
          innerPadding: {
            mode: 'per_edge',
            left: padding,
            top: Math.max(7, Math.round(height * 0.12)),
            bottom: Math.round(height * 0.068),
            right: Math.round(width * 0.255)
          }
        })
        Object.assign(title, {
          fontSize: titleSize,
          color: muted,
          isBolder: false,
          hPosition: 'left',
          letterSpace: '0'
        })
        Object.assign(number, {
          hPosition: 'left',
          vPosition: 'center',
          fontSize: valueSize,
          color: ink,
          isBolder: true,
          formatUnitAsSuffix: true,
          suffixEnable: true,
          suffixColor: muted,
          suffixIsBolder: false,
          suffixFontSize: Math.max(12, Math.round(valueSize * 0.42))
        })
      }
    })
  }
  if (!jobs.length || jobs.length > 28) return
  signal.throwIfAborted()
  const urls = await renderOrnaments(
    ctx,
    jobs.map(job => job.art),
    signal
  ).catch(() => [])
  signal.throwIfAborted()
  if (urls.length === jobs.length && urls.every(Boolean))
    jobs.forEach((job, i) => job.apply(urls[i]))
}
