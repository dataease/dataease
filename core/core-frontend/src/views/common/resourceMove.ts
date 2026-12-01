export type MoveId = string | number
export type MoveKind =
  | 'dashboard'
  | 'dataV'
  | 'dataset'
  | 'datasource'
  | 'data-filling'
  | 'spreadsheet'
export interface MoveNode {
  id: MoveId
  pid?: MoveId
  name: string
  leaf?: boolean
  orgRoot?: boolean
  orgId?: MoveId | null
  oid?: MoveId | null
  weight?: number
  children?: MoveNode[]
}

export function canOfferMove(node: MoveNode | undefined, community: boolean) {
  return (
    !!node && String(node.id) !== '0' && !node.orgRoot && (community || (node.weight ?? 0) >= 9)
  )
}

// A known unassigned resource has orgId=null. Missing metadata must stay unknown.
export function expectedOrg(node?: MoveNode): MoveId | undefined {
  if (node?.orgId !== undefined) return node.orgId ?? '0'
  if (node?.oid !== undefined) return node.oid ?? '0'
}

export function folderChoices(nodes: MoveNode[], source: MoveId, parentOrg?: MoveId): MoveNode[] {
  return nodes
    .filter(node => !node.leaf && String(node.id) !== String(source))
    .map(node => {
      const orgId = expectedOrg(node) ?? (node.orgRoot ? undefined : parentOrg)
      return {
        ...node,
        orgId,
        children: node.children?.length ? folderChoices(node.children, source, orgId) : []
      }
    })
}

export function locateMoveSource(
  nodes: MoveNode[],
  id: MoveId,
  parent?: MoveNode,
  parentOrg?: MoveId
): MoveNode | undefined {
  for (const node of nodes) {
    const orgId = expectedOrg(node) ?? (node.orgRoot ? undefined : parentOrg)
    if (String(node.id) === String(id)) return { ...node, orgId, pid: node.pid ?? parent?.id }
    if (node.children?.length) {
      const found = locateMoveSource(node.children, id, node, orgId)
      if (found) return found
    }
  }
}

// Preserve manual choices while switching between destinations with the same defaults.
export function defaultRetention(source: MoveNode, target: MoveNode): boolean {
  return (
    expectedOrg(source) !== undefined && String(expectedOrg(source)) === String(expectedOrg(target))
  )
}
