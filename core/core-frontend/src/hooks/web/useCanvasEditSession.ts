import { onBeforeUnmount } from 'vue'
import router from '@/router'
import { useEmbedded } from '@/store/modules/embedded'
import { createCanvasEditSession } from '@/utils/canvasEditSession'

/** 加载画布和校验会话共用同一份定位信息，重复的路由参数不能指向唯一的画布。 */
export const useCanvasEditorLocation = (type: 'dashboard' | 'dataV') => {
  const embedded = useEmbedded()
  const editorPath = router.currentRoute.value.path
  const idKey = type === 'dashboard' ? 'resourceId' : 'dvId'
  return () => {
    const { path, query } = router.currentRoute.value
    const id = embedded[idKey] || query[idKey]
    const parent = embedded.pid || query.pid
    const opt = embedded.opt || query.opt
    const template = embedded.templateParams || query.templateParams
    const createType = embedded.createType || query.createType
    if (
      path !== editorPath ||
      Array.isArray(id) ||
      Array.isArray(parent) ||
      Array.isArray(opt) ||
      Array.isArray(template) ||
      Array.isArray(createType)
    ) {
      return { type: '' }
    }
    return { type, id, parent, opt, template, createType }
  }
}

export const useCanvasEditSession = (...args: Parameters<typeof createCanvasEditSession>) => {
  const session = createCanvasEditSession(...args)
  onBeforeUnmount(session.dispose)
  return session
}
