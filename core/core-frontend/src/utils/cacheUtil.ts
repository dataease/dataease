import { changeSession, type Credentials } from '@/config/axios/session'
import { clearConfigRequestCaches } from '@/utils/configRequestCache'
import { clearResourceImages } from '@/utils/resourceImageCache'
import { useCache } from '@/hooks/web/useCache'
const { wsCache } = useCache()
export const clearCache = (source?: Credentials) => {
  changeSession(source)
  clearConfigRequestCaches()
  const keys = [
    'DataEaseKey',
    'TreeSort-backend',
    'app.desktop',
    'de-global-refresh',
    'open-backend',
    'panel-weight',
    'screen-weight',
    'user.exp',
    'user.language',
    'user.name',
    'user.oid',
    'user.time',
    'user.token',
    'user.uid'
  ]
  clearResourceImages()
  keys.forEach(key => {
    wsCache.delete(key)
  })
}
