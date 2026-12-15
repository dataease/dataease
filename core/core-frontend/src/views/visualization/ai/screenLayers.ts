// Keep the screen-only layer roles in sync with NativeScreenLayers.
const decorations = new Set([
  'Picture',
  'GroupArea',
  'CanvasBoard',
  'CanvasIcon',
  'RectShape',
  'CircleShape',
  'SvgTriangle',
  'DynamicBackground',
  'DeDecoration'
])

export function isScreenDecoration(kind: string) {
  return decorations.has(kind)
}
