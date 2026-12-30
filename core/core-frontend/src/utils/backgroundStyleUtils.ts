import { imgUrlTrans } from '@/utils/imgUtils'
import type {
  CommonBackground,
  CornerValues,
  EdgeValues
} from '@/components/visualization/component-background/Types'

/**
 * 判断是否启用背景图模糊
 * @param commonBackground 组件背景配置
 * @returns 是否启用背景图模糊
 */
export function isBlurBgEnabled(commonBackground: CommonBackground | undefined): boolean {
  if (!commonBackground) {
    return false
  }
  const { backdropFilterEnable, backgroundImageEnable, backgroundType, outerImage } =
    commonBackground
  return (
    backdropFilterEnable === true &&
    backgroundImageEnable === true &&
    backgroundType === 'outerImage' &&
    typeof outerImage === 'string'
  )
}

/**
 * 获取边距样式值
 * @param edgeValues 边距配置
 * @param scale 缩放比例
 * @returns CSS 边距样式值
 */
export function getEdgeValuesStyle(edgeValues: EdgeValues | number | undefined, scale = 1): string {
  if (edgeValues === undefined) {
    return '0px'
  }
  if (typeof edgeValues === 'number') {
    return `${edgeValues * scale}px`
  }
  const mode = edgeValues.mode
  const top = (edgeValues.top ?? 0) * scale
  const right = (edgeValues.right ?? 0) * scale
  const bottom = (edgeValues.bottom ?? 0) * scale
  const left = (edgeValues.left ?? 0) * scale
  if (mode === 'uniform') {
    return `${top}px`
  } else if (mode === 'per_edge') {
    return `${top}px ${right}px ${bottom}px ${left}px`
  }
  return `${top}px`
}

/**
 * 获取圆角样式值
 * @param cornerValues 圆角配置
 * @param scale 缩放比例
 * @returns CSS 圆角样式值
 */
export function getCornerValuesStyle(
  cornerValues: CornerValues | number | undefined,
  scale = 1
): string {
  if (cornerValues === undefined) {
    return '0px'
  }
  if (typeof cornerValues === 'number') {
    return `${cornerValues * scale}px`
  }
  const mode = cornerValues.mode
  const topLeft = (cornerValues.topLeft ?? 0) * scale
  const topRight = (cornerValues.topRight ?? 0) * scale
  const bottomLeft = (cornerValues.bottomLeft ?? 0) * scale
  const bottomRight = (cornerValues.bottomRight ?? 0) * scale
  if (mode === 'uniform') {
    return `${topLeft}px`
  } else if (mode === 'per_edge') {
    return `${topLeft}px ${topRight}px ${bottomRight}px ${bottomLeft}px`
  }
  return `${topLeft}px`
}

// A banner can also be used behind a metric. Protect its label and digits without
// changing the stored material, border, color or the appearance of manual replacements.
export function illustrationTreatment(bg?: CommonBackground) {
  if (
    bg?.backgroundImageEnable &&
    bg.backgroundType === 'outerImage' &&
    bg.outerImage &&
    bg.illustration?.reference === bg.outerImage
  )
    return bg.illustration.treatment
}

export function imageBackgroundClass(bg?: CommonBackground, innerType?: string) {
  if (illustrationTreatment(bg)) return 'illustration-background'
  if (innerType === 'DePageHeader') return 'page-header-background'
}

export function imageBackground(bg: CommonBackground, color: string, blur = false) {
  const tone = illustrationTreatment(bg)
  const image = `url(${imgUrlTrans(bg.outerImage!)}) no-repeat`
  // Keep circles and silhouettes proportional at any canvas size. The title occupies the
  // left of a banner. Elsewhere crop toward its subject and keep the text veil full-size.
  if (tone === 'banner') return `${image} right center/auto 100% ${color}`
  if (tone === 'framed') {
    const amount = Number(bg.illustration?.frameWidth)
    const span = (Number.isFinite(amount) ? Math.max(4, Math.min(72, amount)) : 20) + '%'
    const ground = color || 'transparent'
    return `linear-gradient(90deg, ${ground} 2%, transparent 62%) right center/${span} 100% no-repeat, ${image} right center/${span} auto ${ground}`
  }
  if (tone !== 'light' && tone !== 'dark') return `${image}${blur ? ' center/cover' : ' ' + color}`
  const rgb = tone === 'light' ? '255, 255, 255' : '10, 31, 55'
  const veil = (alpha: number) => `rgba(${rgb}, ${alpha})`
  if (bg.illustration?.protect)
    return `linear-gradient(105deg, ${veil(0.96)}, ${veil(0.91)} 68%, ${veil(
      0.74
    )}), ${image} 80% center/cover ${color}`
  return `linear-gradient(105deg, ${veil(0.94)}, ${veil(0.84)} 55%, ${veil(
    0.52
  )}), ${image} 80% center/cover ${color}`
}

/**
 * 生成背景模糊层样式
 * @param commonBackground 组件背景配置
 * @param scale 缩放比例
 * @returns CSS 样式对象
 */
export function getBlurBgStyle(
  commonBackground: CommonBackground | undefined,
  scale = 1
): Record<string, string> {
  if (!isBlurBgEnabled(commonBackground)) {
    return {}
  }
  const { backdropFilter, borderRadius } = commonBackground
  return {
    position: 'absolute',
    inset: '0',
    background: imageBackground(commonBackground, '', true),
    filter: `blur(${backdropFilter ?? 0}px)`,
    borderRadius: getCornerValuesStyle(borderRadius, scale),
    pointerEvents: 'none'
  }
}

/**
 * 生成组件背景样式
 * @param commonBackground 组件背景配置
 * @param options 配置选项
 * @returns CSS 样式对象
 */
export function getComponentBackgroundStyle(
  commonBackground: CommonBackground | undefined,
  options: {
    scale?: number
    isUserView?: boolean
    forceNoPadding?: boolean
  } = {}
): Record<string, string> {
  if (!commonBackground) {
    return {}
  }
  const {
    backdropFilterEnable,
    backdropFilter,
    backgroundColorSelect,
    backgroundColor,
    backgroundImageEnable,
    backgroundType,
    outerImage,
    innerPadding,
    borderRadius
  } = commonBackground
  const { scale = 1, isUserView = false, forceNoPadding = false } = options
  const style: Record<string, string> = {
    padding: forceNoPadding ? '0px' : getEdgeValuesStyle(innerPadding, scale),
    borderRadius: getCornerValuesStyle(borderRadius, scale)
  }
  // 背景色
  let colorRGBA = ''
  if (backgroundColorSelect && backgroundColor) {
    colorRGBA = backgroundColor
  }
  // 背景图
  const blurEnabled = isBlurBgEnabled(commonBackground)
  if (backgroundImageEnable) {
    if (blurEnabled) {
      style['background-color'] = colorRGBA
    } else if (backgroundType === 'outerImage' && typeof outerImage === 'string') {
      style['background'] = imageBackground(commonBackground, colorRGBA)
    } else {
      style['background-color'] = colorRGBA
    }
  } else {
    style['background-color'] = colorRGBA
  }
  // 溢出处理
  if (!isUserView) {
    style['overflow'] = 'hidden'
  }
  if (backdropFilterEnable && !blurEnabled) {
    style['backdrop-filter'] = `blur(${backdropFilter ?? 0}px)`
  }
  return style
}
