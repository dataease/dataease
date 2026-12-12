import { canvas } from './filters'
export const useI18n = () => ({
  t: (key, values) =>
    Array.isArray(values) ? `${key}: ${values.join(',')}` : key,
})
export const deepCopy = (value) => JSON.parse(JSON.stringify(value))
export const Icon = { template: '<span><slot /></span>' }
export const pixelOptions = []
export const baseRules = {}
export const queryTreeApi = async () => [
  { id: 'dv', leaf: true, extraFlag1: true, name: '合成仪表板' },
]
export const findById = async () => ({ data: canvas })
export const viewOptionApi = async () => ({
  data: [{ id: 'view', title: '合成图表', type: 'bar' }],
})
export default { render: () => null }
