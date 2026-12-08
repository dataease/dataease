import type {
  AuthoringCanvasType,
  AuthoringDataset,
  AuthoringPlan
} from '@/api/visualization/authoringTypes'
import { authoringAxisNames } from '@/api/visualization/authoringTypes'
import type { NativeCanvasSnapshot } from './nativeCanvas'

type Item = NativeCanvasSnapshot['componentData'][number]

const add =
  /添加|增加|新增|新建|创建|創建|生成|插入|[加放做画畫](?:一|个|個|张|張|块|塊)|[补補](?:一|上)|\b(?:add|create|insert|generate|build|draw)\b/gi
const query =
  /(?:过滤|過濾|筛选|篩選|查[询詢])(?:器|组件|組件|元件|控件|条件|條件)|(?:个|個|项|項)(?:过滤|過濾|筛选|篩選)(?=$|和|及)|\b(?:filters?|query controls?)\b/i
const chart =
  /[图圖](?!片)|指标卡|指標卡|明细表|明細表|表格|\b(?:chart|graph|table|indicator|kpi)\b/i
const layout =
  /[布佈]局|排版|整[齊齐]|排列|[对對][齐齊]|移[动動]|顶[部端]|頂[部端]|底部|首行|[上下左右]方|\b(?:layout|align|position|arrange|move)\b/i
const remove =
  /删除|刪除|移除|去掉|删掉|刪掉|拿掉|不要(了|这个|這個)|替换|替換|\b(?:remove|delete|replace)\b/i
const vetoRemoval =
  /(?:不要|不必|不能|无需|無需|别|別|勿|保留).{0,6}(?:删除|刪除|移除|去掉|删掉|刪掉|替换|替換)|\b(?:do not|don't|never)\s+(?:remove|delete|replace)\b/i
const clauses = (text: string) => text.split(/[。；;，,\n]|同时|同時|然后|然後|\bthen\b/i)

function requestedAdditions(text: string) {
  let wantsChart = false
  let wantsQuery = false
  for (const clause of clauses(text)) {
    const verbs = [...clause.matchAll(add)]
    for (let i = 0; i < verbs.length; i++) {
      const start = verbs[i].index!
      if (
        /(?:不要|不用|不再|无需|無需|别|別|勿|don't|do not|never)\s*(?:再|自动|自動)?\s*$/i.test(
          clause.slice(0, start)
        )
      )
        continue
      const object = clause
        .slice(start + verbs[i][0].length, verbs[i + 1]?.index)
        .split(
          /绑定|綁定|关联|關聯|作用[在到于於]|用[于於來来](?:筛选|篩選)|\b(?:linked|bound|applied)\s+to\b|\bfor\s+(?:the\s+|existing\s+)?/i
        )[0]
      wantsChart ||= chart.test(object)
      wantsQuery ||= query.test(object)
    }
  }
  return { wantsChart, wantsQuery }
}

export function previewRequested(text: string) {
  const instructions = text.replace(
    /(?:无需|無需|不用|不要)(?:先)?(?:预览|預覽)|(?:no|without) (?:a )?preview/gi,
    ''
  )
  return /(?:预览|預覽|先看看?|先看|先展示|给.{0,3}方案|給.{0,3}方案|给.{0,3}建议|給.{0,3}建議|先.{0,3}确认|先.{0,3}確認|确认后|確認後|不要.{0,5}(?:修改|应用|添加|新增|生成)|不要.{0,5}(?:修改|套用|新增|生成)|如何|怎么做|怎麼做|\b(?:preview|proposal|suggestions?|how (?:can|do|to)|do not apply|don't apply|before applying)\b)/i.test(
    instructions
  )
}

export const chooseFieldsFirst = (text: string) =>
  /先.{0,12}[选選]|(?:让我|讓我|由我|我来|我來).{0,5}[选選].{0,5}(?:字段|欄位|条件|條件)|(?:字段|欄位|条件|條件).{0,3}(?:由我|我来|我來).{0,3}[选選]|\b(?:choose|select|pick)\b.{0,18}\bfirst\b|\blet me (?:choose|pick|select)\b/i.test(
    text
  )

function removalRequested(text: string, item: Item, items: Item[], type: AuthoringCanvasType) {
  if (vetoRemoval.test(text)) return false
  return clauses(text).some(part => {
    if (!remove.test(part) || /保留|不要删|不要刪|\bkeep\b/i.test(part)) return false
    if (
      item.name &&
      part.includes(item.name) &&
      items.filter(c => c.name === item.name).length === 1
    )
      return true
    if (item.innerType !== 'rich-text' || !/富文本|rich\s*text/i.test(part)) return false
    const texts = items.filter(
      c => c.innerType === 'rich-text' && c.isShow !== false && !c.dashboardHidden
    )
    if (texts.length === 1) return texts[0].id === item.id
    const top = /最?上方|页首|頁首|顶[部端]|頂[部端]|首行|\btop\b/i.test(part)
    const bottom = /最?下方|页尾|頁尾|底部|末行|\bbottom\b/i.test(part)
    if (!top && !bottom) return false
    const y = (c: Item) => (type === 'dashboard' ? c.y : c.style.top)
    const edge = (top ? Math.min : Math.max)(...texts.map(y))
    const matches = texts.filter(c => y(c) === edge)
    return matches.length === 1 && matches[0].id === item.id
  })
}

export function canApplyCreation(
  text: string,
  plan: AuthoringPlan,
  added: Item[],
  before: Item[],
  after: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  deletable: Set<string>
) {
  const { wantsChart, wantsQuery } = requestedAdditions(text)
  if (
    (!wantsChart && !wantsQuery) ||
    !added.length ||
    !plan ||
    (!plan.changes?.length && !plan.charts.length)
  )
    return false
  if (previewRequested(text) || plan.questions.length || plan.charts.some(c => c.questions?.length))
    return false
  if (wantsQuery && !added.some(item => item.component === 'VQuery')) return false
  if (wantsChart && !added.some(item => item.component === 'UserView')) return false
  if (remove.test(text) && !vetoRemoval.test(text) && !plan.changes?.some(c => c.op === 'delete'))
    return false
  for (const item of added) {
    const view = after.canvasViewInfo[item.id]
    if (item.component === 'VQuery') {
      if (
        !wantsQuery ||
        !Array.isArray(item.propValue) ||
        !item.propValue.length ||
        !item.propValue.every(
          row =>
            row.field?.id &&
            row.dataset?.id &&
            row.checkedFields?.length &&
            row.checkedFields.every(id => row.checkedFieldsMap?.[id])
        )
      )
        return false
    } else if (
      !wantsChart ||
      item.component !== 'UserView' ||
      ['rich-text', 'picture-group'].includes(view?.type || item.innerType) ||
      !view?.tableId ||
      view.configError ||
      item.state !== 'ready' ||
      !authoringAxisNames.some(axis => view[axis]?.length)
    )
      return false
  }
  for (const c of plan.changes || []) {
    if (c.op === 'addQuery' || (c.op === 'addComponent' && c.values['/component'] === 'UserView'))
      continue
    if (
      c.op === 'set' &&
      c.scope === 'componentData' &&
      layout.test(text) &&
      Object.keys(c.values).every(key =>
        (type === 'dashboard'
          ? ['/x', '/y', '/sizeX', '/sizeY']
          : ['/style/left', '/style/top', '/style/width', '/style/height']
        ).includes(key)
      )
    )
      continue
    const item = c.op === 'delete' && before.find(i => String(i.id) === c.id)
    if (!item || !deletable.has(String(item.id)) || !removalRequested(text, item, before, type))
      return false
  }
  return true
}

export function creationDetails(
  items: Item[],
  canvas: NativeCanvasSnapshot,
  datasets: AuthoringDataset[]
) {
  const source = (id: string) => datasets.find(d => d.id === id)?.name
  return items.map(item => {
    const view = canvas.canvasViewInfo[item.id]
    const fields =
      item.component === 'VQuery'
        ? item.propValue.map(row => [
            row.dataset?.name || source(String(row.dataset?.id)),
            row.field?.name || row.name
          ])
        : authoringAxisNames.flatMap(axis =>
            (view?.[axis] || []).map(f => [source(String(view.tableId)), f.name])
          )
    const names = new Map<string, Set<string>>()
    for (const [dataset, field] of fields) {
      if (!field) continue
      const list = names.get(dataset || '') || new Set<string>()
      list.add(field)
      names.set(dataset || '', list)
    }
    return {
      name: item.name || view?.title,
      sources: [...names].map(([dataset, fields]) => ({ dataset, fields: [...fields] }))
    }
  })
}
