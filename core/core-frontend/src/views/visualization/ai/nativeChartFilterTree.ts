import { cloneDeep } from 'lodash-es'

interface Branch {
  logic?: string
  items?: {
    type?: string
    fieldId?: string
    term?: string
    subTree?: Branch | null
  }[]
}

// A scope can be offered only if the entire fixed tree has field references.
// Never include filter values, drill paths or effective query selections.
export function nativeChartFilterFields(source?: Branch) {
  const ids = new Set<string>()
  let remaining = 128
  function valid(group: Branch, depth: number): boolean {
    if (depth > 8 || !Array.isArray(group?.items) || !group.items.length) return false
    return group.items.every(item => {
      if (--remaining <= 0) return false
      if (item?.subTree) return valid(item.subTree, depth + 1)
      if (depth === 8 || !item?.fieldId) return false
      ids.add(String(item.fieldId))
      return true
    })
  }
  return source && valid(source, 0) ? [...ids] : undefined
}

// Recheck the live field catalog before using an opaque receipt.
export function copyNativeChartFilter(source: Branch, fields: Set<string>) {
  const ids = nativeChartFilterFields(source)
  return ids?.every(id => fields.has(id)) ? cloneDeep(source) : undefined
}

// Only the structure and authorized field references are sent. Existing predicate values stay local.
export function projectNativeChartFilter(source: Branch = {}, parent: number[] = []): unknown {
  return {
    logic: source?.logic === 'or' ? 'or' : 'and',
    items: (source?.items || []).map((item, index) => {
      const position = [...parent, index]
      return item.subTree
        ? projectNativeChartFilter(item.subTree, position)
        : { keep: position, fieldId: String(item.fieldId || ''), term: item.term || '' }
    })
  }
}

type FilterRule =
  | { keep: number[] }
  | { logic: 'and' | 'or'; items: FilterRule[] }
  | {
      fieldId: string
      enumValue?: string[]
      term?: string
      value?: string
      dynamicTimeSetting?: Record<string, string | number>
    }

export function applyNativeChartFilter(original: Branch, proposal: unknown): Branch {
  const tree = proposal as Extract<FilterRule, { items: FilterRule[] }>
  const build = (branch: typeof tree): Branch => ({
    logic: branch.logic,
    items: branch.items.map(rule => {
      if ('keep' in rule) {
        let parent = original
        for (const index of rule.keep.slice(0, -1)) parent = parent?.items?.[index]?.subTree
        const item = parent?.items?.[rule.keep.at(-1)]
        if (!item) throw new Error('Invalid filter reference')
        return cloneDeep(item)
      }
      if ('items' in rule) return { type: 'tree', subTree: build(rule) }
      const common = {
        type: 'item',
        subTree: null,
        fieldId: rule.fieldId,
        filterTypeTime: 'dateValue'
      }
      if (rule.dynamicTimeSetting)
        return {
          ...common,
          filterType: 'logic',
          term: rule.term,
          filterTypeTime: 'dynamicDate',
          dynamicTimeSetting: rule.dynamicTimeSetting
        }
      return rule.enumValue
        ? { ...common, filterType: 'enum', enumValue: rule.enumValue }
        : { ...common, filterType: 'logic', term: rule.term, value: rule.value ?? '' }
    })
  })
  return tree.items.length ? build(tree) : {}
}
