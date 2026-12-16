import { clearConfigRequestCaches } from '@/utils/configRequestCache'
import { clearResourceImages } from '@/utils/resourceImageCache'
import { clearBindings } from '@/utils/platformBinding'
import { defineStore } from 'pinia'
import { store } from '../index'
import { useCache } from '@/hooks/web/useCache'
import { useLocaleStoreWithOut } from './locale'
import { useLocale } from '@/hooks/web/useLocale'
import { getBrowserLanguages, resolveLocale } from '@/utils/locale'
import { requireSwitchLanguage } from '@/utils/languageSwitch'
const { wsCache } = useCache()
const { changeLocale } = useLocale()

interface UserState {
  token: string
  uid: string
  name: string
  oid: string
  language: string
  exp: number
  time: number
  proxyInfo: {
    proxy: boolean
    proxyOid: string | null
    proxySecret: string | null
  }
}

export const userStore = defineStore('user', {
  state: (): UserState => {
    return {
      token: null,
      uid: null,
      name: null,
      oid: null,
      language: 'zh-CN',
      exp: null,
      time: null,
      proxyInfo: {
        proxy: false,
        proxyOid: null,
        proxySecret: null
      }
    }
  },
  getters: {
    getToken(): string {
      return this.token
    },
    getUid(): string {
      return this.uid
    },
    getName(): string {
      return this.name
    },
    getOid(): string {
      return this.oid
    },
    getLanguage(): string {
      return this.language
    },
    getExp(): number {
      return this.exp
    },
    getTime(): number {
      return this.time
    },
    getProxyInfo(): { proxy: boolean; proxyOid: string | null; proxySecret: string | null } {
      return this.proxyInfo
    }
  },
  actions: {
    resetLegacyProxySession() {
      const proxy = wsCache.get('user.proxyInfo')
      const secret = proxy?.proxySecret
      // Legacy proxies used a bare Base64 RSA block. Never keep the administrator token alone.
      if (
        proxy?.proxy &&
        typeof secret === 'string' &&
        secret.length >= 172 &&
        secret.length % 4 === 0 &&
        /^[A-Za-z0-9+/]+={0,2}$/.test(secret)
      ) {
        this.clear()
      }
    },
    async setUser() {
      const user = await import('@/api/user')
      const res = await user.userInfo()
      const data = res.data
      const locale = useLocaleStoreWithOut()
      const localeMap = await locale.getLocaleMap
      data.language = resolveLocale(
        [data.language, wsCache.get('user.language'), ...getBrowserLanguages()],
        localeMap.map(item => item.lang)
      )
      data.token = wsCache.get('user.token')
      data.exp = wsCache.get('user.exp')
      data.time = wsCache.get('user.time')
      const keys: string[] = ['token', 'uid', 'name', 'oid', 'exp', 'time']

      keys.forEach(key => {
        const dkey = key === 'uid' ? 'id' : key
        this[key] = data[dkey]
        wsCache.set('user.' + key, this[key])
      })
      const cachedProxyInfo = wsCache.get('user.proxyInfo')
      if (cachedProxyInfo) {
        this.proxyInfo = cachedProxyInfo
      }
      const previousLanguage = locale.getCurrentLocale?.lang
      await this.setLanguage(data.language)
      if (previousLanguage !== this.language && !window.DataEaseBi) {
        window.location.reload()
      }
    },
    setToken(token: string) {
      wsCache.set('user.token', token)
      this.token = token
    },
    setExp(exp: number) {
      wsCache.set('user.exp', exp)
      this.exp = exp
    },
    setTime(time: number) {
      wsCache.set('user.time', time)
      this.time = time
    },
    setUid(uid: string) {
      wsCache.set('user.uid', uid)
      this.uid = uid
    },
    setName(name: string) {
      wsCache.set('user.name', name)
      this.name = name
    },
    setOid(oid: string) {
      wsCache.set('user.oid', oid)
      this.oid = oid
    },
    setProxyInfo(proxyInfo: {
      proxy: boolean
      proxyOid: string | null
      proxySecret: string | null
    }) {
      wsCache.set('user.proxyInfo', proxyInfo)
      this.proxyInfo = proxyInfo
    },
    async setLanguage(language: string) {
      const locale = useLocaleStoreWithOut()
      language = await requireSwitchLanguage(language)
      language = await changeLocale(language)
      wsCache.set('user.language', language)
      this.language = language
      locale.setLang(language)
    },
    clear() {
      clearConfigRequestCaches()
      clearBindings()
      clearResourceImages()
      const keys: string[] = ['token', 'uid', 'name', 'oid', 'language', 'exp', 'time', 'proxyInfo']
      keys.forEach(key => wsCache.delete('user.' + key))
    }
  }
})

export const useUserStoreWithOut = () => {
  return userStore(store)
}
