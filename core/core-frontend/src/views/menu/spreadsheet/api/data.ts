import request from '@/config/axios'
import { DataEaseError } from '@/config/axios/error'
import type { PluginFieldValuesRequest, TablePluginConfig } from '../types/plugin'

export const isDatasetPermissionError = (error: unknown): error is DataEaseError =>
  error instanceof DataEaseError && error.messageKey === 'i18n_no_dataset_permission'

/**
 * 查询明细表 / 透视表数据。
 *
 * 返回整个响应体（含 code / msg / data），便于调用方判定业务错误：
 * - code === 0：成功，调用方取 res.data。
 * - code !== 0：判定为获取数据出错，抛出的 Error.message 即后端 msg，
 *   由渲染层作为异常原因展示在占位符的 tooltip 中。
 */
export const queryData = async (data: TablePluginConfig): Promise<any> => {
  try {
    const res = await request.post({
      url: '/spreadsheetData/queryData',
      data,
      handleErrorLocally: isDatasetPermissionError
    })
    if (res?.code !== undefined && res.code !== 0) {
      throw new Error(res.msg || 'Query data failed')
    }
    return res
  } catch (error) {
    if (error instanceof Error) {
      throw error
    }
    // 兼容旧接口返回的字符串错误。
    throw new Error(typeof error === 'string' ? error : 'Query data failed')
  }
}

export const queryFieldValues = async (data: PluginFieldValuesRequest): Promise<string[]> => {
  const res = await request.post({ url: '/spreadsheetData/queryFieldValues', data })
  return Array.isArray(res?.data)
    ? res.data.filter((value): value is string => typeof value === 'string')
    : []
}
