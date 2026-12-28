import type { DatasetEntry } from '@/api/aiVisualization'
import type { Tree } from '@/views/visualized/data/dataset/form/CreatDsGroup.vue'

export interface DatasetOption {
  id: string
  name: string
  disabled?: boolean
  children?: DatasetOption[]
}

// Preserve the native folder order but expose only leaves authorized for this AI session.
// A just-created dataset can reach the catalog before the editor refreshes its tree.
export function authoringDatasets(
  catalog: DatasetEntry[],
  tree?: Tree[],
  unavailable = new Set<string>()
) {
  const available = new Map(catalog.map(item => [item.id, item]))
  const labels = new Map<string, string>()
  const names = new Set<string>()
  const duplicate = new Set<string>()
  for (const { name } of catalog) {
    if (names.has(name)) duplicate.add(name)
    names.add(name)
  }
  function leaf(item: DatasetEntry, folders: string[]): DatasetOption {
    const { id, name } = item
    labels.set(id, duplicate.has(name) ? [...folders, name].join(' / ') : name)
    available.delete(id)
    return { id, name, disabled: unavailable.has(id) }
  }
  function visit(nodes: Tree[], folders: string[]): DatasetOption[] {
    const choices: DatasetOption[] = []
    for (const node of nodes) {
      const id = String(node.id)
      const item = available.get(id)
      if (item) {
        choices.push(leaf(item, folders))
      } else if (node.children?.length) {
        const children = visit(node.children, id === '0' ? folders : [...folders, node.name])
        if (id === '0') choices.push(...children)
        else if (children.length) choices.push({ id: 'folder-' + id, name: node.name, children })
      }
    }
    return choices
  }
  const options = visit(tree || [], [])
  for (const item of available.values()) options.push(leaf(item, []))
  return { options, labels }
}

export type DatasetDirectory = ReturnType<typeof authoringDatasets>
