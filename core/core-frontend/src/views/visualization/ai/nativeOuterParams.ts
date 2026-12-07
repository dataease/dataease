import request from '@/config/axios'
import { isEqual } from 'lodash-es'
import type { VisualizationScope } from '@/api/aiVisualization'
import type { AuthoringPlan, AuthoringProof } from '@/api/visualization/authoringTypes'

interface Parameter {
  name: string
  enabled: boolean
  required: boolean
  useDefault: boolean
  defaultValue?: string | null
  targets: {
    chart?: string
    field?: string
    filter?: string
    conditionId?: string
    mode?: string
  }[]
}
interface ParamState {
  enabled: boolean
  parameters: Parameter[]
}
export interface OuterParamPreview {
  contentId: string | null
  before: ParamState
  after: ParamState
}
export const hasOuterParams = (plan?: AuthoringPlan) =>
  !!plan?.changes?.some(
    c => c.scope === 'canvasStyleData' && c.op === 'set' && '/outerParams' in c.values
  )

export async function outerParameters(
  proof: AuthoringProof,
  scope: VisualizationScope,
  plan: AuthoringPlan,
  expectedContentId: string | null | undefined,
  commit: boolean
): Promise<OuterParamPreview> {
  const { resourceId, action, canvasType } = scope
  const response = await request.post({
    url:
      '/ai/conversations/' +
      proof.sessionId +
      '/executions/' +
      proof.executionId +
      '/visualization-outer-parameters',
    data: {
      application: {
        contextVersion: proof.contextVersion,
        draftVersion: proof.draftVersion,
        action,
        canvasType,
        resourceId,
        plan
      },
      expectedContentId: expectedContentId ?? null,
      commit
    },
    handleErrorLocally: true
  })
  return response.data
}

export function outerParamDifferences(preview: OuterParamPreview, title: (id: string) => string) {
  const result: { id?: string; path: string; from: unknown; to: unknown }[] = []
  if (preview.before.enabled !== preview.after.enabled)
    result.push({
      path: '/outerParams/enabled',
      from: preview.before.enabled,
      to: preview.after.enabled
    })
  const before = new Map(preview.before.parameters.map(p => [p.name, p]))
  const after = new Map(preview.after.parameters.map(p => [p.name, p]))
  const keys = ['enabled', 'required', 'useDefault', 'defaultValue', 'targets'] as const
  const display = (v: unknown) =>
    Array.isArray(v)
      ? v.map(target =>
          target.chart
            ? title(target.chart) + ' (' + target.field + ')'
            : title(target.filter) + ' (' + target.conditionId + ', ' + target.mode + ')'
        )
      : v
  for (const name of new Set([...before.keys(), ...after.keys()])) {
    const a = before.get(name),
      b = after.get(name)
    for (const key of keys)
      if (!isEqual(a?.[key], b?.[key]))
        result.push({
          path: '/outerParams/' + name + '/' + key,
          from: display(a?.[key]),
          to: display(b?.[key])
        })
  }
  return result
}
