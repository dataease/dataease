import type { NativeCanvasSnapshot } from './nativeCanvas'

export const chartPreviewCell = { width: 380, height: 216 }
export const chartPreviewGrid = { columns: 1, items: [] }

// Render one proposed native view in a standalone frame, with its original data and renderer.
export function frameNativeChart(
  canvas: NativeCanvasSnapshot,
  item: NativeCanvasSnapshot['componentData'][number],
  view: ChartObj
): NativeCanvasSnapshot {
  return {
    resource: canvas.resource,
    canvasStyleData: { ...canvas.canvasStyleData, ...chartPreviewCell },
    componentData: [
      {
        ...item,
        canvasId: 'canvas-main',
        x: 1,
        y: 1,
        sizeX: 1,
        sizeY: 1,
        style: { ...item.style, left: 0, top: 0, ...chartPreviewCell }
      }
    ],
    canvasViewInfo: { [view.id]: view }
  }
}
