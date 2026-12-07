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
  if (!requested.length) return
  const rows = await queryTreeApi({ busiFlag: type, resourceTable: 'core' })
  const names = new Map<string, string>()
  const visit = (nodes: BusiTreeNode[]) => {
    for (const node of nodes) {
      if (node.leaf) names.set(String(node.id), node.name)
      else if (node.children) visit(node.children)
    }
  }
  if (Array.isArray(rows)) visit(rows)
  if (requested.some(([, id]) => id !== '' && (typeof id !== 'string' || !names.has(id))))
    throw Error(useI18n('ai_authoring').t('outdated'))
  return names
}
