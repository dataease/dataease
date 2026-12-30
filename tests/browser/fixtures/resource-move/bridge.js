import messages from '@/locales/zh-CN'
import { ElMessage } from 'element-plus-secondary'

const params = new URLSearchParams(location.search)
export const useAppStoreWithOut = () => ({ getXpackValid: params.get('edition') !== 'community' })
export const useI18n = () => ({
  t: key => key.split('.').reduce((value, part) => value?.[part], messages) ?? key
})
export class DataEaseError extends Error {}
export const presentError = (error, message) => ElMessage.error(message || error.message)

const folder = (id, pid, name, orgId, children = []) => ({ id, pid, name, orgId, weight: 9, children })
const sourceId = '90000000000000002'
const sourceType = params.get('source')
const child = folder('23', sourceId, '应排除的后代', '7')
export const source = {
  ...folder(
    sourceId,
    22,
    '待移动目录',
    '7',
    sourceType === 'empty' || sourceType === 'leaf' || sourceType === 'hidden'
      ? []
      : [{ ...child, leaf: sourceType === 'leaf-only' }]
  ),
  leaf: sourceType === 'leaf'
}
const current = folder('22', '21', 'M 当前父目录', '7', [source])
export const treeData = [
  folder('0', undefined, 'root', null, [
    folder('21', '0', 'Z 同组织', '7', [folder('25', '21', 'Z 备选', '7'), current, folder('24', '21', 'A 归档', '7')]),
    { ...folder('61', '0', 'A 只读目录', '7'), weight: 1 },
    folder('51', '0', 'M 跨组织', '8', [folder('52', '51', '跨组织目标', '8')])
  ])
]
async function list() {
  if (params.get('mode') === 'failure') throw new Error('fixture load failure')
  return treeData
}
export { list as tree, list as queryTreeApi, list as getDatasetTree, list as listDatasources, list as listDataFillingForms }

export async function move(payload) {
  const response = await fetch('/fixture/move', { method: 'POST', body: JSON.stringify(payload) })
  if (!response.ok) {
    const body = await response.json()
    throw Object.assign(new DataEaseError(body.msg), body)
  }
}

export { move as moveResource, move as moveDatasetTree }
