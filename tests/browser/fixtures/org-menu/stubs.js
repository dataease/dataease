import { h } from 'vue'

export default { render: () => null }
export const Icon = {
  render() {
    return h('span', this.$slots.default?.())
  }
}
export const useI18n = () => ({ t: key => key })
export const useUserStoreWithOut = () => ({ getUid: '1' })
export const lazyTreeApi = async () => ({
  data: {
    nodes: [
      ...Array.from({ length: 30 }, (_, index) => ({
        id: String(index + 1),
        name: `组织${index + 1}`,
        hasChildren: false
      })),
      { id: '31', name: '   ', hasChildren: false }
    ]
  }
})
export const sysOrgMemberPageApi = async () => ({ data: { records: [], total: 0 } })
export const sysOrgMemberRoleOptionsApi = async () => ({ data: [] })
const unexpectedWrite = () => {
  throw new Error('Unexpected organization operation in layout fixture')
}
export const deleteApi = unexpectedWrite
export const sysOrgMemberRemoveApi = unexpectedWrite
export const sysOrgMemberSwitchRoleApi = unexpectedWrite
export const rsaEncryp = unexpectedWrite
export const ensureDekey = unexpectedWrite
