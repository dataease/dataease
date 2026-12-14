import { createConfigRequestCache } from '@/utils/configRequestCache'
import { setImageMaxFileSizeMb } from '@/utils/imageUploadLimit'
import request from '@/config/axios'

// 获取权限路由
export const getRoleRouters = async (): Promise<Array<AppCustomRouteRecordRaw>> => {
  return request.get({ url: '/menu/query' }).then(res => {
    return res?.data
  })
}

const loadDefaultSettings = async (): Promise<Record<string, string | number>> => {
  return request.get({ url: '/sysParameter/defaultSettings' }).then(res => {
    return res?.data
  })
}

const applyDefaultSettings = (settings: Record<string, string | number>) => {
  setImageMaxFileSizeMb(settings?.['image.maxFileSizeMb'])
  return settings
}

const defaultSettingsCache = createConfigRequestCache(loadDefaultSettings)
export const getDefaultSettings = () => loadDefaultSettings().then(applyDefaultSettings)
export const getCachedDefaultSettings = (force = false) =>
  defaultSettingsCache.get(force).then(applyDefaultSettings)
export const invalidateDefaultSettings = () => defaultSettingsCache.clear()
