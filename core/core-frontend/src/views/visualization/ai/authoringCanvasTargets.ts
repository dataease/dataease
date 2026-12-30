import { queryTreeApi } from '@/api/visualization/dataVisualization'
import type { AuthoringCanvasType, NativeEditChange } from '@/api/visualization/authoringTypes'
import type { BusiTreeNode } from '@/models/tree/TreeNode'
import { useI18n } from '@/hooks/web/useI18n'

export const isEmbeddedTarget = (path: string) => /^\/propValue\/\d+\/screenId$/.test(path)

export async function embeddedTargetNames(changes: NativeEditChange[], type: AuthoringCanvasType) {
  const requested = changes.flatMap(c =>
    c.scope === 'componentData' && c.op === 'set'
      ? Object.entries(c.values).filter(([path]) => isEmbeddedTarget(path))
      : []
  )
  const jumpPages = changes.flatMap(c => {
    if (c.op !== 'set' || !Array.isArray(c.values['/jumps'])) return []
    return c.values['/jumps'].flatMap(row =>
      typeof row.targetCanvas === 'string' ? [row.targetCanvas] : []
    )
  })
  if (!requested.length && !jumpPages.length) return
  const rows = await Promise.all(
    (jumpPages.length ? ['dashboard', 'dataV'] : [type]).map(busiFlag =>
      queryTreeApi({ busiFlag, resourceTable: 'core' })
    )
  )
  const names = new Map<string, string>()
  const visit = (nodes: BusiTreeNode[]) => {
    for (const node of nodes) {
      if (node.leaf) names.set(String(node.id), node.name)
      else if (node.children) visit(node.children)
    }
  }
  rows.forEach(tree => {
    if (Array.isArray(tree)) visit(tree)
  })
  if (
    jumpPages.some(id => !names.has(id)) ||
    requested.some(([, id]) => id !== '' && (typeof id !== 'string' || !names.has(id)))
  )
    throw Error(useI18n('ai_authoring').t('outdated'))
  return names
}
