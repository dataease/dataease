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

// Page headers carry the author's title and need their own space on a screen.
export function isScreenDecoration(item: { component: string; innerType?: string }) {
  return item.innerType !== 'DePageHeader' && decorations.has(item.component)
}
