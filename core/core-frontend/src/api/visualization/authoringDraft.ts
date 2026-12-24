import request from '@/config/axios'
import type { AuthoringCanvasType, AuthoringPlan, AuthoringProof } from './authoringTypes'

interface AuthoringDraft {
  requestId: string
  proof: AuthoringProof
  plan: AuthoringPlan
  componentIds: Record<string, string>
  canvas: {
    pid: string | number
    name: string
    busiFlag: AuthoringCanvasType
    componentData: string | unknown[]
    canvasStyleData: string | object
    canvasViewInfo: object
  }
}

export async function createAuthoringDraft(draft: AuthoringDraft): Promise<string> {
  const { componentData, canvasStyleData, ...rest } = draft.canvas
  const result = await request.post({
    url: '/visualizationDraft/create',
    data: {
      ...draft,
      canvas: {
        ...rest,
        componentData:
          typeof componentData === 'string' ? componentData : JSON.stringify(componentData),
        canvasStyleData:
          typeof canvasStyleData === 'string' ? canvasStyleData : JSON.stringify(canvasStyleData)
      }
    }
  })
  return result.data
}
