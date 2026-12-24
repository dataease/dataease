import { cloneDeep, pick } from 'lodash-es'
import { useEmitt } from '@/hooks/web/useEmitt'
import { dvMainStoreWithOut } from '@/store/modules/data-visualization/dvMain'
import { useI18n } from '@/hooks/web/useI18n'
import { querySubjectWithGroupApi } from '@/api/visualization/dataVisualization'
import type { NativeEditChange } from '@/api/visualization/authoringTypes'
import { adaptComponentTheme } from '@/utils/canvasStyle'
import { normalizeCanvasStyle } from '@/utils/normalizeCanvasStyle'
import { forEachCanvasComponent } from '@/utils/canvasComponentTree'
import type { NativeCanvasSnapshot } from './nativeCanvas'

interface ThemeRow {
  id: string
  name: string
  details: string
}

export interface DashboardThemeOption extends ThemeRow {
  themeId?: string
}

export interface AuthoringThemeTemplate extends ThemeRow {
  previousTitle?: string
  title: string
}

async function readableTemplates(): Promise<ThemeRow[]> {
  const response = await querySubjectWithGroupApi({})
  return response.data.flat()
}

export async function dashboardThemeOptions(): Promise<DashboardThemeOption[]> {
  const rows = await readableTemplates()
  return rows.flatMap(row => {
    try {
      const style = JSON.parse(row.details)
      if (!style?.dashboard || !style.component) return []
      return [
        {
          ...row,
          id: String(row.id),
          themeId: style.themeId == null ? undefined : String(style.themeId)
        }
      ]
    } catch {
      return []
    }
  })
}

export async function hydrateAuthoringThemeTemplate(
  snapshot: NativeCanvasSnapshot,
  changes: NativeEditChange[]
): Promise<AuthoringThemeTemplate | undefined> {
  const ids = changes.flatMap(change =>
    change.op === 'set' && change.scope === 'canvasStyleData' && '/subjectTemplate' in change.values
      ? [change.values['/subjectTemplate']]
      : []
  )
  if (!ids.length) return
  const { t } = useI18n()
  const rows = await readableTemplates()
  const row = rows.find(item => String(item.id) === ids[0])
  if (ids.length !== 1 || !row) throw new Error(t('ai_authoring.outdated'))
  const currentTheme = snapshot.canvasStyleData.themeId
  const previous = rows.find(item => {
    if (!currentTheme) return false
    try {
      return JSON.parse(item.details).themeId === currentTheme
    } catch {
      return false
    }
  })
  return {
    id: String(row.id),
    name: row.name,
    details: row.details,
    title: t(row.name),
    previousTitle: previous && t(previous.name)
  }
}

export async function authoringThemeTemplateStillAvailable(
  chosen: Pick<DashboardThemeOption, 'id' | 'details'>
) {
  const rows = await readableTemplates()
  return rows.some(item => String(item.id) === chosen.id && item.details === chosen.details)
}

// The native picker replaces canvasStyleData and adapts component styles. Operate only on
// the candidate snapshot. Keep its style object identity for the pending grid validation.
export function applyAuthoringThemeTemplate(
  snapshot: NativeCanvasSnapshot,
  template: Pick<AuthoringThemeTemplate, 'details'>
) {
  const style = JSON.parse(template.details)
  if (!style?.dashboard || !style.component) return false
  style.dashboard.showGrid ||= false
  const next = normalizeCanvasStyle(style, 'dashboard')
  const before = snapshot.canvasStyleData
  if (before.themeId && next.themeId === before.themeId) return []
  for (const key of Object.keys(before)) {
    if (!Object.hasOwn(next, key)) delete before[key]
  }
  Object.assign(before, next)
  const changed = new Set<string>()
  for (const component of snapshot.componentData) {
    adaptComponentTheme(component, before, snapshot.canvasViewInfo, 'dashboard')
  }
  forEachCanvasComponent(snapshot.componentData, component => {
    if (component.id != null) changed.add(String(component.id))
  })
  return [...changed]
}

export function previewDashboardTheme(
  source: NativeCanvasSnapshot,
  option: DashboardThemeOption
): NativeCanvasSnapshot {
  const draft = cloneDeep(source)
  if (!applyAuthoringThemeTemplate(draft, option))
    throw Error(useI18n().t('ai_authoring.editor.theme_apply_error'))
  // A template can come from another dashboard. Its saved geometry signatures do not describe this page.
  const previous = source.canvasStyleData.dashboard
  const next = draft.canvasStyleData.dashboard
  if ('verifiedGrids' in previous)
    Object.assign(next, { verifiedGrids: cloneDeep(previous.verifiedGrids) })
  else if ('verifiedGrids' in next) delete next.verifiedGrids
  return draft
}

export function applyDashboardThemeStyles(draft: NativeCanvasSnapshot): void {
  const store = dvMainStoreWithOut()
  const { emitter } = useEmitt()
  const styles = new Map<string, NativeCanvasSnapshot['componentData'][number]>()
  forEachCanvasComponent(draft.componentData, item => styles.set(String(item.id), item))
  store.setCanvasStyle(cloneDeep(draft.canvasStyleData))
  forEachCanvasComponent(store.componentData, item => {
    const id = String(item.id)
    const prepared = styles.get(id)
    if (!prepared) return
    // Only the native theme adapter's component-level styles are applied here. The layout
    // action owns geometry and the editor keeps the existing mounted instances and selection.
    const live = item as NativeCanvasSnapshot['componentData'][number]
    live.commonBackground = cloneDeep(prepared.commonBackground)
    Object.assign(
      live.style,
      pick(prepared.style, ['color', 'headFontColor', 'headFontActiveColor'])
    )
    const next = draft.canvasViewInfo[id]
    const view = store.canvasViewInfo[id]
    if (
      view &&
      next &&
      !view.configError &&
      (item.component === 'UserView' || item.component === 'VQuery')
    ) {
      view.customStyle = cloneDeep(next.customStyle)
      view.customAttr = cloneDeep(next.customAttr)
    }
  })
  emitter.emit('onSubjectChange')
  for (const [id, item] of styles) {
    if (item.component === 'UserView' && store.canvasViewInfo[id])
      emitter.emit('renderChart-' + id, store.canvasViewInfo[id])
  }
}
