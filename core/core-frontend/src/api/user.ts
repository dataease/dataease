import request from '@/config/axios'
import { requireSwitchLanguage } from '@/utils/languageSwitch'
import { useI18n } from '@/hooks/web/useI18n'

export const mountedOrg = (keyword?: string) =>
  request.post({ url: '/org/mounted', data: { keyword } })

export const switchOrg = (id: number | string) => request.post({ url: `/user/switch/${id}` })

export const userInfo = () => request.get({ url: '/user/info' })

export const searchRoleApi = () => request.get({ url: '/role/query' })

export const userOptionForRoleApi = data => request.post({ url: '/user/role/option', data })

export const userSelectedForRoleApi = (page: number, limit: number, data) =>
  request.post({ url: `/user/role/selected/${page}/${limit}`, data })

export const userPageApi = (page: number, limit: number, data) =>
  request.post({ url: `/user/pager/${page}/${limit}`, data })

export const memberPageApi = (page: number, limit: number, data) =>
  request.post({ url: `/user/mumberPager/${page}/${limit}`, data })

export const userCreateApi = data => request.post({ url: '/user/create', data })

export const userEditApi = data => request.post({ url: '/user/edit', data })

export const personEditApi = data => request.post({ url: '/user/personEdit', data })

export const roleOptionForUserApi = data => request.post({ url: '/role/user/option', data })

export const userDelApi = uid => request.post({ url: `/user/delete/${uid}` })

export const queryFormApi = uid => request.get({ url: `/user/queryById/${uid}` })

export interface PersonInfo {
  id: string
  account: string
  name: string
  email?: string
  enable?: boolean
  phone?: string | number
  phonePrefix?: string
  roleIds?: string[]
  roleNames?: string[]
  mfaEnable: boolean
  origin: number
  ip?: string
}

export const personInfoApi = (withRoleNames = false) =>
  request.get<Promise<IResponse<PersonInfo>>>({
    url: '/user/personInfo',
    params: withRoleNames ? { withRoleNames } : undefined
  })

export const ipInfoApi = () => request.get({ url: `/user/ipInfo` })

export const roleCreateApi = data => request.post({ url: '/role/create', data })

export const roleEditApi = data => request.post({ url: '/role/edit', data })

export const roleDetailApi = rid => request.get({ url: `/role/detail/${rid}` })

export const roleDelApi = rid => request.post({ url: `/role/delete/${rid}` })

export const unMountUserApi = data => request.post({ url: '/role/unMountUser', data })

export const mountUserApi = data => request.post({ url: '/role/mountUser', data })

export const searchExternalUserApi = keyword =>
  request.get({ url: '/role/searchExternalUser/' + keyword })

export const mountExternalUserApi = data => request.post({ url: '/role/mountExternalUser', data })

export const switchLangApi = async (data: { lang?: unknown }) => {
  const lang = await requireSwitchLanguage(data?.lang)
  const response = await request.post({
    url: '/user/switchLanguage',
    data: { lang },
    handleErrorLocally: true
  })
  if (response?.code !== 0) {
    throw new Error(response?.msg || useI18n().t('common.language_switch_failed'))
  }
  return response
}

export const downExcelTemplateApi = () =>
  request.post({ url: '/user/excelTemplate', responseType: 'blob' })

export const importUserApi = data =>
  request.post({
    url: '/user/batchImport',
    headersType: 'multipart/form-data',
    data
  })

export const downErrorRecordApi = (key: string) =>
  request.get({ url: `/user/errorRecord/${key}`, responseType: 'blob' })

export const clearErrorApi = (key: string) => {
  request.get({ url: `/user/clearErrorRecord/${key}` })
}

export const batchDelApi = data => request.post({ url: '/user/batchDel', data })

export const defaultPwdApi = () => request.get({ url: '/user/defaultPwd' })

export const resetPwdApi = uid => request.post({ url: `/user/resetPwd/${uid}` })

export const userUnlockApi = uid => request.post({ url: `/user/unlock/${uid}` })

export const switchEnableApi = data => request.post({ url: '/user/enable', data })
