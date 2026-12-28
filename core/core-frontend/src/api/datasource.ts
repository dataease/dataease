import type { QueryRequest } from '@/config/axios/queryScope'
import request from '@/config/axios'
import { nameTrim } from '@/utils/utils'

export interface DatasetOrFolder {
  name: string
  id?: number | string
  pid?: number | string
  nodeType: 'folder' | 'dataset'
  union?: Array<{}>
  allFields?: Array<{}>
}

interface Fields {
  fields: Array<{}>
  data: Array<{}>
}
export interface FieldData {
  allFields: Array<{}>
  data: Fields
}

export interface Dataset {
  id: string
  pid: string
  name: string
  union?: Array<{}>
  allFields?: Array<{}>
}

export interface Table {
  datasourceId: string
  name: string
  tableName: string
  type: string
  unableCheck?: boolean
}

export const listDatasources = data => {
  return request
    .post({ url: '/datasource/tree', data: { ...data, ...{ busiFlag: 'datasource' } } })
    .then(res => {
      return res?.data
    })
}

export const getTableField = (data = {}) => request.post({ url: '/datasource/getTableField', data })

export const syncApiTable = (data = {}) => request.post({ url: '/datasource/syncApiTable', data })

export const syncApiDs = (data = {}) => request.post({ url: '/datasource/syncApiDs', data })

export const listDatasourceTables = async (
  data = {},
  handleErrorLocally = false
): Promise<IResponse> => {
  return request.post({ url: '/datasource/getTables', data, handleErrorLocally }).then(res => {
    return res
  })
}

export const getTableStatus = async (data = {}): Promise<IResponse> => {
  return request.post({ url: '/datasource/getTableStatus', data }).then(res => {
    return res
  })
}

export const getSchema = (data = {}) => {
  return request.post({ url: '/datasource/getSchema', data })
}

export const previewCronNextTimes = (data = {}) => {
  return request.post({ url: '/datasource/cronNextTimes', data }).then(res => {
    return res?.data || []
  })
}

export const previewData = (data = {}) => {
  return request.post({ url: '/datasource/previewData', data }).then(res => {
    return res?.data
  })
}
export const validate = (data = {}) => {
  return request.post({ url: '/datasource/validate', data })
}

export const isShowFinishPage = async () => {
  return request.get({ url: '/datasource/showFinishPage' })
}

export const setShowFinishPage = (data = {}) => {
  return request.post({ url: '/datasource/setShowFinishPage', data })
}
export const latestUse = async (data = {}) => {
  return request.post({ url: '/datasource/latestUse', data })
}

export const validateById = (id: number) => request.get({ url: '/datasource/validate/' + id })

export const save = async (data = {}): Promise<Dataset> => {
  nameTrim(data)
  return request.post({ url: '/datasource/save', data }).then(res => {
    return res?.data
  })
}

export const perDeleteDatasource = async (id): Promise<boolean> => {
  return request.post({ url: `/datasource/perDelete/${id}`, data: {} }).then(res => {
    return res?.data
  })
}

export const update = async (data = {}): Promise<Dataset> => {
  nameTrim(data)
  return request.post({ url: '/datasource/update', data }).then(res => {
    return res?.data
  })
}

export const move = async (data = {}): Promise<Dataset> => {
  return request.post({ url: '/datasource/move', data }).then(res => {
    return res?.data
  })
}

export const reName = async (data = {}): Promise<Dataset> => {
  nameTrim(data)
  return request.post({ url: '/datasource/reName', data }).then(res => {
    return res?.data
  })
}

export const createFolder = async (data = {}): Promise<Dataset> => {
  nameTrim(data)
  return request.post({ url: '/datasource/createFolder', data }).then(res => {
    return res?.data
  })
}

export const checkRepeat = async (data = {}): Promise<Dataset> => {
  return request.post({ url: '/datasource/checkRepeat', data }).then(res => {
    return res?.data
  })
}

export const checkApiItem = async (data = {}, queryRequest?: QueryRequest): Promise<IResponse> => {
  return request.post({ url: '/datasource/checkApiDatasource', data, queryRequest }).then(res => {
    return res
  })
}

export const getDatasetTree = async (data = {}): Promise<IResponse> => {
  return request
    .post({ url: '/datasetTree/tree', data: { ...data, ...{ busiFlag: 'dataset' } } })
    .then(res => {
      return res?.data
    })
}

export const getDsTree = async (data = {}): Promise<IResponse> => {
  return request
    .post({ url: '/datasource/tree', data: { ...data, ...{ busiFlag: 'datasource' } } })
    .then(res => {
      return res?.data
    })
}

export const deleteById = (data: { id: number; rootOrgNode?: boolean }) =>
  request.post({ url: '/datasource/deleteDs', data })

export const getById = (id: number) => request.get({ url: '/datasource/get/' + id })

export const getHidePwById = (id: number) => request.get({ url: '/datasource/hidePw/' + id })

export const getSimpleDs = (id: number) => request.get({ url: '/datasource/getSimpleDs/' + id })

export const uploadFile = async (data): Promise<IResponse> => {
  return request
    .post({
      url: '/datasource/uploadFile',
      data,
      loading: true,
      headersType: 'multipart/form-data;'
    })
    .then(res => {
      return res
    })
}

export const loadRemoteFile = async (data = {}) => {
  return request.post({ url: '/datasource/loadRemoteFile', data })
}

export const previewAppend = async (data = {}) => {
  return request.post({ url: '/datasource/append/preview', data })
}

export const confirmAppend = async (data = {}) => {
  return request.post({ url: '/datasource/append/confirm', data })
}

export const validateAppend = async (data = {}) => {
  return request.post({ url: '/datasource/append/validate', data })
}

export const validateSourceFile = async (data = {}) => {
  return request.post({ url: '/datasource/append/validate/source', data })
}

export const saveAppendRule = async (data = {}) => {
  return request.post({ url: '/datasource/append/rule/save', data })
}

export const getAppendRule = (datasourceId: number | string) =>
  request.get({ url: '/datasource/append/rule/' + datasourceId })

export const appendNotifications = (datasourceId: number | string) =>
  request.get({ url: '/datasource/append/notifications/' + datasourceId })

export const exportAppendErrors = (batchId: number | string) =>
  request.get({ url: '/datasource/append/errors/' + batchId, responseType: 'blob' })

export const listSyncRecord = (page: number, limit: number, dsId: number | string) =>
  request.post({ url: '/datasource/listSyncRecord/' + dsId + '/' + page + '/' + limit })

export const getDeEngine = () => request.get({ url: '/engine/getEngine' })

export const getEngineSchema = (data = {}) => request.post({ url: '/engine/getSchema', data })

export const supportSetKey = () => request.get({ url: '/engine/supportSetKey' })

export interface PhysicalTable {
  tableName: string
  name?: string
}

export interface PhysicalField {
  originName: string
  name?: string
  type?: string
  fieldType?: string
}
