import type { QueryRequest } from '@/config/axios/queryScope'
import { defineStore } from 'pinia'
import { store } from '@/store'
import { queryTreeApi, queryBusiTreeApi } from '@/api/visualization/dataVisualization'
import { getDatasetTree } from '@/api/dataset'
import { listDatasources } from '@/api/datasource'
import type { BusiTreeRequest, BusiTreeNode } from '@/models/tree/TreeNode'
import { pathValid } from '@/store/modules/permission'
import { useCache } from '@/hooks/web/useCache'
import { useAppStoreWithOut } from '@/store/modules/app'
const appStore = useAppStoreWithOut()
const { wsCache } = useCache()
export interface InnerInteractive {
  rootManage: boolean
  anyManage: boolean
  treeNodes: BusiTreeNode[]
  leafNodeCount: number
  menuAuth: boolean
}

interface InteractiveState {
  data: Record<number, InnerInteractive>
}

const apiMap = [queryTreeApi, queryTreeApi, getDatasetTree, listDatasources]

const busiFlagMap = ['dashboard', 'dataV', 'dataset', 'datasource']

export const interactiveStore = defineStore('interactive', {
  state: (): InteractiveState => ({
    data: {}
  }),
  getters: {
    getPanel(): InnerInteractive {
      return this.data[0]
    },
    getScreen(): InnerInteractive {
      return this.data[1]
    },
    getDataset(): InnerInteractive {
      return this.data[2]
    },
    getDatasource(): InnerInteractive {
      return this.data[3]
    },
    getData(): InteractiveState['data'] {
      return this.data
    }
  },
  actions: {
    async setInteractive(
      param: BusiTreeRequest,
      resParam?: object,
      isCurrent: () => boolean = () => true,
      queryRequest?: QueryRequest
    ) {
      if (!isCurrent()) return
      const flag = busiFlagMap.findIndex(item => item === param.busiFlag)
      const menuAuth = Boolean(hasMenuAuth(flag) || window.DataEaseBi || appStore.getIsIframe)
      let res = resParam
      if (!menuAuth) {
        res = []
      } else if (!resParam) {
        const method = apiMap[flag]
        res =
          queryRequest && flag < 2 ? await queryTreeApi(param, queryRequest) : await method(param)
      }
      // 请求返回时会话可能已经变化，树节点和权限权重必须一起拒绝过期写入。
      if (!isCurrent()) return
      const result = convertInteractive(res, menuAuth)
      // 复用弹窗只查询已发布资源，返回的树可能缺少用于判断创建权限的根目录。
      if (param.resourceTable !== 'snapshot') {
        this.data[flag] = result
        if (flag === 0) {
          wsCache.set('panel-weight', convertLocalStorage(result))
        }
        if (flag === 1) {
          wsCache.set('screen-weight', convertLocalStorage(result))
        }
      }
      return queryRequest ? result : res
    },
    async initInteractive(refresh?: boolean, isCurrent: () => boolean = () => true) {
      if (!isCurrent()) return
      if (refresh) {
        await this.loadBusiInteractive(isCurrent)
        return
      }
      const tasks: Promise<unknown>[] = []
      let index = 4
      while (index--) {
        if (!this.data[index] || refresh) {
          const param: BusiTreeRequest = {
            busiFlag: busiFlagMap[index]
          }
          tasks.push(this.setInteractive(param, undefined, isCurrent))
        }
      }
      await Promise.all(tasks)
    },
    async loadBusiInteractive(isCurrent: () => boolean = () => true) {
      if (!isCurrent()) return
      const param = {}
      for (let i = 0; i < busiFlagMap.length; i++) {
        const key = busiFlagMap[i]
        if (window.DataEaseBi || appStore.getIsIframe || hasMenuAuth(i)) {
          param[key] = { busiFlag: key }
        }
      }
      const data = await queryBusiTreeApi(param)
      if (!isCurrent()) return
      for (const busiKey in data) {
        const res = data[busiKey]
        this.setInteractive(param[busiKey], res, isCurrent)
      }
    },
    clear() {
      this.data = {}
      wsCache.set('panel-weight', {})
      wsCache.set('screen-weight', {})
    }
  }
})

export const interactiveStoreWithOut = () => interactiveStore(store)

const convertInteractive = (list, menuAuth: boolean): InnerInteractive => {
  const treeNodes: BusiTreeNode[] = list ?? []
  const root = treeNodes.find(node => String(node.id) === '0' && !node.leaf)
  const result: InnerInteractive = {
    rootManage: (root?.weight ?? 0) >= 7,
    anyManage: false,
    treeNodes,
    leafNodeCount: 0,
    menuAuth
  }
  const stack = [...treeNodes]
  let leafNodeCount = 0
  while (stack.length) {
    const node = stack.pop()
    if (!node['leaf'] && node['weight'] >= 7) {
      result.anyManage = true
      // break
    }
    if (node['leaf'] && node['weight']) {
      ++leafNodeCount
    }
    if (node?.children?.length) {
      node.children.forEach(kid => stack.push(kid))
    }
  }
  result.leafNodeCount = leafNodeCount
  return result
}

const hasMenuAuth = (flag: number): boolean => {
  let path = '/panel/index'
  if (flag === 1) {
    path = '/screen/index'
  } else if (flag === 2) {
    path = '/data/dataset'
  } else if (flag === 3) {
    path = '/data/datasource'
  }
  const valid = pathValid(path)
  return valid
}

const convertLocalStorage = (data?: InnerInteractive) => {
  if (!data?.leafNodeCount) {
    return {}
  }
  const result = {}
  const treeNodes = data.treeNodes
  const stack = [...treeNodes]
  while (stack.length) {
    const node = stack.pop()
    if (node.leaf) {
      const { id, weight } = node
      result[id] = weight
    }
    if (node.children?.length) {
      node.children.forEach(kid => stack.push(kid))
    }
  }
  return result
}
