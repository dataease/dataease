import { ElMessage } from 'element-plus-secondary'
import { useI18n } from '@/hooks/web/useI18n'
import type { DataEaseError, ErrorBody } from '@/config/axios/error'
import router from '@/router'
import {
  bindingNonce,
  bindingReturnPath,
  bindingSessionHeaders,
  discardRejectedBindingToken,
  type PendingBinding
} from './platformBinding'

const storageKey = 'de-binding-failure'
const messages = [
  'binding_expired',
  'binding_session_missing',
  'binding_failed',
  'wecom_bind_ip',
  'binding_provider_failed_code',
  'binding_provider_identity_missing',
  'wecom_bind_member'
] as const

export type BindingFailure = {
  key: (typeof messages)[number]
  code?: string
}

const providerNames: Record<number, string> = {
  1: 'LDAP',
  2: 'OIDC',
  3: 'CAS',
  4: 'userCenter.lark',
  5: 'userCenter.dingtalk',
  6: 'userCenter.wechat',
  7: 'userCenter.international_lark',
  9: 'OAuth2',
  10: 'SAML2'
}

export const bindingProviderName = (origin: number) => {
  const name = providerNames[origin]
  return name?.startsWith('userCenter.') ? useI18n().t(name) : name
}

const validCode = (value: unknown): value is string =>
  typeof value === 'string' && /^-?[1-9][0-9]{0,8}$/.test(value)

// Never carry the provider's text, URL or callback credentials across navigation.
export const callbackFailure = (pending: PendingBinding, error: unknown): BindingFailure => {
  const { origin } = pending
  const failure = error as DataEaseError | undefined
  if (failure?.messageKey === 'i18n_platform_bind_invalid') return { key: 'binding_expired' }
  if (failure?.category === 'UNAUTHENTICATED') {
    discardRejectedBindingToken(pending, failure.config?.headers?.['X-DE-TOKEN'])
    return {
      key: bindingSessionHeaders(pending)['X-DE-TOKEN']
        ? 'binding_expired'
        : 'binding_session_missing'
    }
  }
  if ([4, 7].includes(origin) && failure?.messageKey === 'i18n_bind_identity_missing') {
    return { key: 'binding_provider_identity_missing' }
  }
  if (origin !== 6) return { key: 'binding_failed' }
  switch (failure?.messageKey) {
    case 'i18n_wecom_bind_ip':
      return { key: 'wecom_bind_ip' }
    case 'i18n_wecom_bind_member':
      return { key: 'wecom_bind_member' }
    case 'i18n_wecom_bind_code': {
      const code = (failure.response?.data as ErrorBody)?.args?.[0]
      if (validCode(code)) return { key: 'binding_provider_failed_code', code }
    }
  }
  return { key: 'binding_failed' }
}

const show = ({ key, code }: BindingFailure, origin: number) => {
  const { t } = useI18n()
  const provider = bindingProviderName(origin)
  const messageKey = key === 'binding_failed' && provider ? 'binding_provider_failed' : key
  const message = t('userCenter.' + messageKey, code ? [provider, code] : [provider])
  if (key === 'binding_expired') ElMessage.warning(message)
  else ElMessage.error(message)
}

export const returnAfterFailure = (pending: PendingBinding | null, failure: BindingFailure) => {
  const path = pending?.returnPath || '/'
  const origin = pending?.origin ?? 0
  const noticeId = bindingNonce()
  try {
    sessionStorage.setItem(
      storageKey,
      JSON.stringify({
        ...failure,
        noticeId,
        path,
        origin,
        expiresAt: Date.now() + 30000
      })
    )
  } catch {
    show(failure, origin)
    return
  }
  const missingSession = pending && !bindingSessionHeaders(pending)['X-DE-TOKEN']
  const target = missingSession ? '/login?' : '/user-center/index?tab=1&'
  window.location.replace(window.location.origin + path + '#' + target + 'bindNotice=' + noticeId)
}

export const consumeBindingFailure = () => {
  const { path, query, hash } = router.currentRoute.value
  const { bindNotice, ...remaining } = query
  if (typeof bindNotice !== 'string' || !bindNotice) return
  try {
    const raw = sessionStorage.getItem(storageKey)
    if (!raw) return
    const notice = JSON.parse(raw)
    if (notice?.noticeId !== bindNotice || notice.path !== bindingReturnPath()) return
    sessionStorage.removeItem(storageKey)
    void router.replace({ path, query: remaining, hash })
    if (
      !(notice.expiresAt > Date.now()) ||
      !Number.isInteger(notice.origin) ||
      !messages.includes(notice.key) ||
      (notice.key === 'binding_provider_failed_code' && !validCode(notice.code))
    )
      return
    show(
      {
        key: notice.key,
        code: notice.key === 'binding_provider_failed_code' ? notice.code : undefined
      },
      notice.origin
    )
    return { office: [4, 5, 6, 7].includes(notice.origin) }
  } catch {
    // Storage can be unavailable on the login page.
  }
}
