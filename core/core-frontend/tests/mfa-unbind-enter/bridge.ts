const words = {
  'common.personal_info': '个人信息',
  'common.edit': '编辑',
  'common.refresh': '刷新',
  'commons.save': '保存',
  'user.name': '姓名',
  'userCenter.invalid': '失效',
  'userCenter.enable': '启用',
  'commons.unbind': '取消绑定',
  'dataset.cancel': '取消',
  'setting_mfa.mfa_code': '验证码',
  'setting_mfa.code_input_msg': '请输入六位验证码',
  'setting_mfa.unbind_confirm': '确认取消绑定 MFA？'
}
export const useI18n = () => ({ t: key => words[key] || key })
export const useUserStoreWithOut = () => ({
  getUid: location.search === '?admin' ? '1' : '100',
  setUser: () => undefined
})
export const useAppStoreWithOut = () => ({ getXpackValid: false })
export const useCache = () => ({ wsCache: { get: () => null } })
export const requireSwitchLanguage = async lang => lang

export default {
  currentRoute: { value: { query: { tab: '1' } } },
  async get({ url, params }) {
    if (url === '/user/mfabound') return { data: true }
    if (url === '/perSetting/mfaStatus') return { data: 0 }
    const target = new URL(url, location.href)
    if (params) target.search = new URLSearchParams(params).toString()
    const response = await fetch(target)
    if (!response.ok) throw new Error('Profile request failed')
    return response.json()
  },
  async post({ url, data }) {
    const response = await fetch(url, { method: 'POST', body: JSON.stringify(data) })
    if (!response.ok) throw new Error('Request failed')
    return response.json()
  }
}
