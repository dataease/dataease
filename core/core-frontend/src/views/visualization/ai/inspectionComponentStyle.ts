import type { AuthoringCanvasType } from '@/api/visualization/authoringTypes'
import nativeComponents from '@/custom-component/component-list'
import { findDecoration } from '@/custom-component/de-decoration/component_details/config'
import type { createQueryView } from '@/views/chart/components/editor/util/newChartView'
import type { NativeCanvasSnapshot } from './nativeCanvas'
import type { InspectionLocation } from './inspectionPeers'
import type { AddInspectionStyle, InspectionStyleField } from './inspectionStyleValue'
import { inspectionColorKey } from './inspectionStyleValue'

type Item = InspectionLocation['item']
type QueryStyle = ReturnType<typeof createQueryView>['customStyle']['component']

const registered = new Set(nativeComponents.map(component => component.component))
const geometric = new Set(['CircleShape', 'RectShape', 'SvgTriangle'])
// CommonAttr hides the wrapper background controls for these large-screen materials.
const materialSurfaces = new Set([
  'CanvasBoard',
  'CanvasIcon',
  'CircleShape',
  'RectShape',
  'DeDecoration',
  'DynamicBackground'
])
const bold = { normal: 'chart.close', bold: 'chart.open' }
const italic = { normal: 'chart.close', italic: 'chart.open' }
const queryBold = { '': 'chart.close', bold: 'chart.open' }
const queryItalic = { '': 'chart.close', italic: 'chart.open' }

function wrapperStyle(item: Item, chart: boolean, add: AddInspectionStyle) {
  const bg = item.commonBackground
  if (!bg) return
  const selector = chart ? 'background-overall-component' : undefined
  const component = 'component'
  const path = 'commonBackground'
  if (!bg.backgroundImageEnable && inspectionColorKey(bg.backgroundColor)) {
    add(
      component,
      path,
      'visualization.background',
      [['backgroundColorSelect', 'chart.show', 'switch', 'all']],
      selector
    )
    if (bg.backgroundColorSelect) {
      add(
        component,
        path,
        'visualization.background',
        [['backgroundColor', 'chart.color', 'color', 'all']],
        selector
      )
    }
  }
  // Only the driving value of a uniform shorthand is rendered. Its dormant per-edge
  // values are also present in saved components after the native editor is opened.
  for (const [key, label, edges] of [
    [
      'innerPadding',
      'visualization.inner_padding',
      [
        ['top', 'visualization.edge_top'],
        ['right', 'visualization.edge_right'],
        ['bottom', 'visualization.edge_bottom'],
        ['left', 'visualization.edge_left']
      ]
    ],
    [
      'borderRadius',
      'visualization.board_radio',
      [
        ['topLeft', 'visualization.corner_top_left'],
        ['topRight', 'visualization.corner_top_right'],
        ['bottomRight', 'visualization.corner_bottom_right'],
        ['bottomLeft', 'visualization.corner_bottom_left']
      ]
    ]
  ] as const) {
    if (key === 'innerPadding' && item.component === 'Group') continue
    const settings = bg[key]
    const uniform = path + '.' + key + '.uniform'
    if (typeof settings === 'number') {
      add(
        component,
        path,
        label,
        [[key, 'visualization.inner_padding_shorthand_mode_uniform', 'spacing', 'all', uniform]],
        selector
      )
    } else if (settings?.mode === 'uniform') {
      add(
        component,
        path + '.' + key,
        label,
        [
          [
            edges[0][0],
            'visualization.inner_padding_shorthand_mode_uniform',
            'spacing',
            'all',
            uniform
          ]
        ],
        selector
      )
    } else if (settings?.mode === 'axis') {
      // Existing axis-mode data uses the first and left values for opposite edges/corners.
      add(
        component,
        path + '.' + key,
        label,
        [edges[0], edges[3]].map<InspectionStyleField>(([edge, name]) => [
          edge,
          name,
          'spacing',
          'all',
          path + '.' + key + '.axis.' + edge
        ]),
        selector
      )
    } else if (settings?.mode === 'per_edge') {
      add(
        component,
        path + '.' + key,
        label,
        [...edges].map<InspectionStyleField>(([edge, name]) => [edge, name, 'spacing', 'all']),
        selector
      )
    }
  }
  if (bg.backdropFilterEnable) {
    add(
      component,
      path,
      'visualization.background',
      [['backdropFilter', 'chart.backdrop_blur', 'spacing', 'all']],
      selector
    )
  }
}

function borderStyle(item: Item, chart: boolean, add: AddInspectionStyle) {
  const { style, component } = item
  if (
    !['solid', 'dashed', 'dotted'].includes(style?.borderStyle) ||
    item.innerType === 'VQuery' ||
    ['DeDecoration', 'DynamicBackground', 'VQuery'].includes(component)
  )
    return
  const selector = chart ? 'border-style' : undefined
  const shape = geometric.has(component)
  // Shape strokes belong to the drawing. A circle is always round; the SVG triangle
  // renders its color and width straight onto a polygon, without a CSS line pattern.
  const border = (field: string) => (shape ? 'shape.stroke.' : 'component.style.') + field
  if (Number(style.borderWidth) > 0 && inspectionColorKey(style.borderColor)) {
    add(
      'component',
      'style',
      'visualization.board',
      [['borderActive', 'chart.show', 'switch', 'all', border('borderActive')]],
      selector
    )
    if (style.borderActive) {
      add(
        'component',
        'style',
        'visualization.board',
        [
          ['borderWidth', 'chart.line_width', 'size', 'all', border('borderWidth')],
          ['borderColor', 'chart.color', 'color', 'all', border('borderColor')]
        ],
        selector
      )
      if (component !== 'SvgTriangle')
        add(
          'component',
          'style',
          'visualization.board',
          [['borderStyle', 'chart.line_type', 'line', 'all', border('borderStyle')]],
          selector
        )
    }
  }
  if (style.borderActive && !['SvgTriangle', 'CircleShape'].includes(component))
    add(
      'component',
      'style',
      'visualization.board',
      [['borderRadius', 'chart.border_radius', 'spacing', 'all', border('borderRadius')]],
      selector
    )
}

function navigationStyle(item: Item, add: AddInspectionStyle) {
  const pages = Array.isArray(item.propValue)
    ? item.propValue.filter(page => !page.hidden && page.title)
    : []
  if (!pages.length || !item.style?.showTabTitle) return
  const label = 'visualization.tab_title'
  add('component', 'style', label, [
    ['activeFontSize', 'visualization.active_font_size', 'fontSize'],
    ['headFontActiveColor', 'visualization.head_font_active_color', 'color'],
    ['headHorizontalPosition', 'chart.text_h_position', 'align'],
    ['fontWeight', 'chart.bolder', 'choice', undefined, 'navigation.fontWeight', bold],
    ['fontStyle', 'chart.italic', 'choice', undefined, 'navigation.fontStyle', italic],
    [
      'textDecoration',
      'visualization.text_decoration',
      'choice',
      undefined,
      'navigation.decoration',
      { none: 'chart.close', underline: 'chart.open' }
    ]
  ])
  if (pages.length > 1) {
    add('component', 'style', label, [
      ['fontSize', 'chart.font_size', 'fontSize', undefined, 'navigation.inactive.fontSize'],
      ['headFontColor', 'visualization.head_font_color', 'color']
    ])
  }
  if (item.titleBackground?.enable) {
    const roles = [['active', 'visualization.active_title_background']]
    if (pages.length > 1 && !item.titleBackground.multiply)
      roles.push(['inActive', 'visualization.inactive_title_background'])
    for (const [role, name] of roles) {
      const bg = item.titleBackground[role]
      if (bg?.backgroundColorSelect && !bg.backgroundImageEnable) {
        add('component', 'titleBackground.' + role, name, [
          ['backgroundColor', 'chart.color', 'color']
        ])
      }
    }
  }
}

function queryStyle(item: Item, q: QueryStyle, add: AddInspectionStyle) {
  const path = 'customStyle.component'
  if (q.title?.trim()) {
    add('view', path, 'chart.title', [
      ['titleShow', 'chart.show', 'switch', undefined, 'view.customStyle.text.show']
    ])
    if (q.titleShow) {
      add('view', path, 'chart.title', [
        ['titleColor', 'chart.text_color', 'color', undefined, 'view.customStyle.text.color'],
        [
          'titleLayout',
          'chart.text_h_position',
          'align',
          undefined,
          'view.customStyle.text.hPosition'
        ]
      ])
    }
  }
  // The native empty-query placeholder has no field or action buttons, even when
  // default styles and btnList are present.
  const visible = Array.isArray(item.propValue)
    ? item.propValue.filter(condition => condition.visible)
    : []
  if (!visible.length) return
  if (q.queryConditionWidth !== 0)
    add('view', path, 'v_query.query_condition', [
      ['bgColor', 'chart.background', 'color'],
      ['borderColor', 'visualization.border_color', 'color'],
      ['queryConditionHeight', 'visualization.query_condition_height', 'size']
    ])
  if (visible.length > 1)
    add('view', path, 'v_query.query_condition', [
      ['queryConditionSpacing', 'visualization.query_condition_space', 'spacing']
    ])
  if (q.queryConditionWidth !== 0 && q.placeholderShow !== false) {
    add('view', path, 'v_query.query_condition', [
      ['text', 'chart.text_color', 'color'],
      ['placeholderSize', 'chart.font_size', 'fontSize']
    ])
  }
  if (q.labelShow && visible.some(condition => condition.name)) {
    add('view', path, 'visualization.query_condition_name', [
      ['fontSize', 'chart.font_size', 'fontSize'],
      ['labelColor', 'chart.text_color', 'color'],
      ['fontWeight', 'chart.bolder', 'choice', undefined, undefined, queryBold],
      ['fontStyle', 'chart.italic', 'choice', undefined, undefined, queryItalic],
      ['nameboxSpacing', 'visualization.query_name_space2', 'spacing']
    ])
  }
  if (Array.isArray(q.btnList) && q.btnList.some(btn => ['sure', 'clear', 'reset'].includes(btn))) {
    add('view', path, 'visualization.button_text', [
      ['fontSizeBtn', 'chart.font_size', 'fontSize'],
      ['btnColor', 'visualization.button_color', 'color']
    ])
    if (q.labelShow)
      add('view', path, 'visualization.button_text', [
        ['fontWeightBtn', 'chart.bolder', 'choice', undefined, undefined, queryBold],
        ['fontStyleBtn', 'chart.italic', 'choice', undefined, undefined, queryItalic]
      ])
    if (q.btnList.includes('sure'))
      add('view', path, 'visualization.button_text', [
        ['labelColorBtn', 'chart.text_color', 'color']
      ])
  }
}

export function inspectionComponentStyles(
  canvas: NativeCanvasSnapshot,
  type: AuthoringCanvasType,
  location: InspectionLocation,
  chart: boolean,
  add: AddInspectionStyle
) {
  const { item } = location
  if (!registered.has(item.component) || item.component === 'GroupArea') return
  if (type === 'dashboard' || !materialSurfaces.has(item.component)) wrapperStyle(item, chart, add)
  borderStyle(item, chart, add)
  const navigation = item.component === 'DeTabs' || item.component === 'DeScreen'
  // Chart and query property panels differ from CommonStyleSet. Picture groups
  // open the native material panel even though their component is UserView.
  const commonControls =
    item.innerType === 'picture-group' ||
    (!chart &&
      item.component !== 'VQuery' &&
      item.innerType !== 'VQuery' &&
      !['DeDecoration', 'DynamicBackground'].includes(item.component))
  if (commonControls && (!navigation || item.style?.showTabTitle))
    add('component', 'style', 'visualization.style', [
      ['opacity', 'visualization.opacity', 'opacity']
    ])
  if (item.component === 'DeDecoration' && findDecoration(item.innerType)?.setup) {
    // The native decoration receives precisely these two slots. They are meaningful
    // only within the same renderer, including decorations already saved on a canvas.
    const role = 'decoration.' + item.innerType
    add('component', 'style', 'visualization.decoration', [
      ['color0', 'ai_authoring.review.decoration_primary', 'color', undefined, role + '.color0'],
      ['color1', 'ai_authoring.review.decoration_secondary', 'color', undefined, role + '.color1']
    ])
  }
  if (geometric.has(item.component)) {
    add('component', 'style', 'visualization.background', [
      ['backgroundColor', 'chart.color', 'color', undefined, 'shape.fill.color']
    ])
  }
  if (navigation) navigationStyle(item, add)
  if (item.component === 'DeTimeClock' || item.component === 'ScrollText') {
    // The marquee starts at numeric 400; the native bold control writes normal/bold.
    const weight = String(item.style?.fontWeight)
    const weightChoices = ['400', '700'].includes(weight)
      ? { ...bold, [weight]: weight === '400' ? bold.normal : bold.bold }
      : bold
    add('component', 'style', 'chart.text', [
      ['fontSize', 'chart.font_size', 'fontSize'],
      ['color', 'chart.text_color', 'color'],
      ['fontFamily', 'chart.font_family', 'font'],
      ['fontWeight', 'chart.bolder', 'choice', undefined, undefined, weightChoices],
      ['letterSpacing', 'chart.letter_space', 'spacing'],
      ['fontStyle', 'chart.italic', 'choice', undefined, undefined, italic],
      ['textAlign', 'chart.text_h_position', 'align']
    ])
  }
  if (item.component === 'VQuery' || item.innerType === 'VQuery') {
    const style = canvas.canvasViewInfo[item.id]?.customStyle as ChartStyle & {
      component?: QueryStyle
    }
    if (style?.component) queryStyle(item, style.component, add)
  }
}
