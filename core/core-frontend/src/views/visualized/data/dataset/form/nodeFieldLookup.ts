import type { Node } from './util'

type LookupNode = Pick<
  Node,
  'id' | 'datasourceId' | 'tableName' | 'type' | 'info' | 'sqlVariableDetails'
>

export const nodeFieldLookup = (node: LookupNode, isCross: boolean) => {
  const { id, datasourceId, tableName, type, info, sqlVariableDetails } = node
  return { id, datasourceId, tableName, type, info, sqlVariableDetails, isCross }
}

export const matchesNodeFieldLookup = (
  lookup: ReturnType<typeof nodeFieldLookup>,
  node: LookupNode | undefined,
  isCross: boolean
) => !!node && JSON.stringify(lookup) === JSON.stringify(nodeFieldLookup(node, isCross))
