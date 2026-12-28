import type { MaterialBundle } from '@/api/material'
import type { ReviewPixels } from '@/api/aiVisualization'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { AuthoringCanvasType } from '@/api/visualization/authoringTypes'

export const previewReady = 'de-authoring-native-preview-ready'
export const previewProgress = 'de-authoring-native-preview-progress'
export const previewRendered = 'de-authoring-native-preview-rendered'
export const previewFailed = 'de-authoring-native-preview-failed'
export const previewData = 'de-authoring-native-preview-data'
export const previewThumbnail = 'de-authoring-native-preview-thumbnail'
export type CapturePreview = () => Promise<ReviewPixels | undefined>

// A dedicated return port keeps even the masked thumbnail off the page's message bus.
export function requestThumbnail(
  target: Window,
  requestId: number
): Promise<ReviewPixels | undefined> {
  return new Promise(resolve => {
    const { port1, port2 } = new MessageChannel()
    const finish = (value?: ReviewPixels) => {
      window.clearTimeout(timer)
      port1.close()
      resolve(value)
    }
    const timer = window.setTimeout(() => finish(), 1800)
    port1.onmessage = event => finish(event.data)
    port1.onmessageerror = () => finish()
    target.postMessage({ type: previewThumbnail, requestId }, location.origin, [port2])
  })
}

export interface NativePreviewScene {
  reviewKey?: number
  waitForChartData?: boolean
  waitForArtwork?: boolean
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
