import type { SortParam, SpreadSheet } from '@antv/s2'
import Decimal from 'decimal.js'
import dayjs from 'dayjs'

export interface DetailSortState {
  current?: SortParam
}

// 年周、年季和时分秒没有完整日期，按各段数值比较
const dateOrder = new Intl.Collator('zh', { numeric: true })

/**
 * 只转换排序键，保留原始明细值和显示格式
 */
function sortValue(value: string | number, deType: number) {
  if (value == null || value === '') return null
  if (deType === 1 && /^\d{4}[-/]\d{1,2}[-/]\d{1,2}/.test(String(value))) {
    const time = dayjs(value).valueOf()
    return Number.isFinite(time) ? time : value
  }
  if ([2, 3, 4].includes(deType) && typeof value === 'string') {
    const text = value.trim()
    if (!text) return null
    // 数值维度以字符串返回，保留超出 JS 安全精度的有效数字
    if (Number.isFinite(Number(text))) return new Decimal(text)
  }
  return value
}

/**
 * 空值始终放在末尾，同值保留原顺序
 */
function detailComparator(deType: number): SortParam['sortFunc'] {
  return ({ data, sortFieldId, sortMethod }) => {
    const direction = sortMethod === 'asc' ? 1 : -1
    return data
      .map(row => ({ row, key: sortValue(row[sortFieldId], deType) }))
      .sort(({ key: x }, { key: y }) => {
        if (x === y) return 0
        if (x == null || y == null) return x == null ? 1 : -1
        if (typeof x === 'string' && typeof y === 'string') {
          if (deType === 1) return dateOrder.compare(x, y) * direction
          return (x < y ? -1 : 1) * direction
        }
        if (typeof x === 'string' || typeof y === 'string') return typeof x === 'string' ? 1 : -1
        if (x instanceof Decimal) return x.comparedTo(y) * direction
        if (y instanceof Decimal) return -y.comparedTo(x) * direction
        return (x - y) * direction
      })
      .map(item => item.row)
  }
}

/**
 * 仅绑定查看数据弹窗生成的临时明细表，切轴重建 S2 时恢复该轴的排序
 */
export function bindDetailSort(
  sheet: SpreadSheet,
  fields: ChartViewField[],
  state: DetailSortState
) {
  const apply = () => {
    const current = state.current
    // S2 的 RANGE_SORT 会合并其他列的旧条件，这里直接替换当前表格的排序条件
    sheet.dataCfg.sortParams = current ? [current] : []
    sheet.store.set('sortMethodMap', current ? { [current.sortFieldId]: current.sortMethod } : {})
  }
  sheet.store.set('sortDetails', (sortFieldId: string, sortMethod?: 'asc' | 'desc') => {
    const field = fields.find(item => item.dataeaseName === sortFieldId)
    state.current =
      sortMethod && field
        ? { sortFieldId, sortMethod, sortFunc: detailComparator(field.deType) }
        : undefined
    apply()
    sheet.render(true)
  })
  apply()
}
