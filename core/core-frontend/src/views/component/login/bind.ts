import request from '@/config/axios'
import {
  BIND_NONCE_HEADER,
  bindingGatewayPath,
  bindingSessionHeaders,
  bindingNonce,
  bindingReturnPath,
  saveBinding,
  type PendingBinding,
  type PreparedBinding
} from '@/utils/platformBinding'

export const bindingVerificationMethodApi = () => {
  return request.get<Promise<{ data: 'MFA' | 'PASSWORD' | 'UNAVAILABLE' }>>({
    url: '/platform/bind/verificationMethod'
  })
}

export const prepareBindApi = async (
  origin: number,
  credentials: { pwd?: string; mfaCode?: string }
) => {
  const nonce = bindingNonce()
  const res = await request.post({
    url: '/platform/bind/prepare',
    data: { origin, returnPath: bindingReturnPath(), ...credentials },
    headers: { [BIND_NONCE_HEADER]: nonce }
  })
  const prepared = res.data as PreparedBinding
  saveBinding(prepared, nonce)
  return prepared
}

export const bindApi = (pending: PendingBinding, code: string) => {
  const origin = pending.origin
  if (origin === 9 || origin === 10) {
    return request.post({
      url: '/platform/bind/exchange',
      data: { state: pending.state, origin, code },
      headers: { [BIND_NONCE_HEADER]: pending.nonce },
      handleErrorLocally: true
    })
  }
  if (bindingGatewayPath(origin)) {
    return request.post({
      url: `/login/platformBinding/${origin}`,
      data: { state: pending.state },
      headers: bindingSessionHeaders(pending),
      handleErrorLocally: true
    })
  }
  const prefixMapping = { 4: 'lark', 5: 'dingtalk', 6: 'wecom', 7: 'larksuite' }
  const url = `/${prefixMapping[origin]}/bind`
  return request.post({
    url,
    data: { state: pending.state, code },
    headers: { [BIND_NONCE_HEADER]: pending.nonce },
    handleErrorLocally: true
  })
}

export const unBindApi = (origin: number, account: string) => {
  return request.post({
    url: `/user/unBind/${origin}`,
    data: { origin, account },
    handleErrorLocally: true
  })
}

export const bindStatusApi = (detail = false) => {
  return request.get({ url: detail ? '/user/bindStatus?detail=true' : '/user/bindStatus' })
}

export const queryCategoryStatus = () => {
  const url = `/setting/authentication/status`
  return request.get({ url })
}
