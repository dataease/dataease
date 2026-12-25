import type { MaterialBundle } from '@/api/material'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { AuthoringCanvasType } from '@/api/visualization/authoringTypes'

export const previewReady = 'de-authoring-native-preview-ready'
export const previewProgress = 'de-authoring-native-preview-progress'
export const previewRendered = 'de-authoring-native-preview-rendered'
export const previewFailed = 'de-authoring-native-preview-failed'
export const previewData = 'de-authoring-native-preview-data'

export interface NativePreviewScene {
  reviewKey?: number
  waitForChartData?: boolean
  canvas: Pick<NativeCanvasSnapshot, 'componentData' | 'canvasViewInfo' | 'canvasStyleData'>
  canvasId: string
  type: AuthoringCanvasType
  resourceId?: string
  name: string
  parentId?: string
  sourceTemplateId?: string
  materialBundle?: MaterialBundle
  cachedData?: Record<string, Chart['data']>
  chartFilters: Record<string, Partial<Chart['chartExtRequest']>>
  cell?: { width: number; height: number }
  columns?: number
  rows?: number
}
