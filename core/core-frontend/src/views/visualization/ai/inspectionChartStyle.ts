import type { AbstractChartView } from '@/views/chart/components/js/panel/types'
import { hasInspectionCategoryPalette } from './inspectionChartRepairs'
import { resolveAxisLineColor } from '@/views/chart/components/js/util'
import type { InspectionLocation } from './inspectionPeers'
import type { AddInspectionStyle, InspectionStyleField as Field } from './inspectionStyleValue'

const fontSize: Field = ['fontSize', 'chart.font_size', 'fontSize']
const fontColor: Field = ['color', 'chart.text_color', 'color']
const textFields: Field[] = [
  fontSize,
  fontColor,
  ['fontFamily', 'chart.font_family', 'font'],
  ['letterSpace', 'chart.letter_space', 'spacing'],
  ['isBolder', 'chart.bolder', 'switch'],
  ['isItalic', 'chart.italic', 'switch'],
  ['fontShadow', 'chart.font_shadow', 'switch'],
  ['hPosition', 'chart.text_h_position', 'align']
]

export function inspectionChartStyles(
  item: InspectionLocation['item'],
  view: ChartObj,
  definition: AbstractChartView,
  add: AddInspectionStyle
) {
  const style = view.customStyle
  const attr = view.customAttr
  if (
    view.title?.trim() &&
    !item.dashboardHidden &&
    item.innerType !== 'picture-group' &&
    view.type !== 'picture-group' &&
    ((item.innerType !== 'rich-text' && view.type !== 'rich-text') ||
      style?.text?.richTextTitleEnabled)
  ) {
    add(
      'view',
      'customStyle.text',
      'chart.title',
      [['show', 'chart.show', 'switch', 'title']],
      'title-selector'
    )
    if (style?.text?.show)
      add('view', 'customStyle.text', 'chart.title', textFields, 'title-selector')
  }
  const symbols = {
    circle: 'chart.line_symbol_circle',
    square: 'chart.line_symbol_rect',
    triangle: 'chart.line_symbol_triangle',
    diamond: 'chart.line_symbol_diamond'
  }
  const legend = style?.legend
  if (legend && definition.properties.includes('legend-selector')) {
    add('view', 'customStyle.legend', 'chart.legend', [['show', 'chart.show', 'switch']])
    if (legend.show) {
      const horizontal: Record<string, string> = {
        left: 'chart.text_pos_left',
        right: 'chart.text_pos_right'
      }
      const vertical: Record<string, string> = {
        top: 'chart.text_pos_top',
        bottom: 'chart.text_pos_bottom'
      }
      if (legend.vPosition !== 'center') horizontal.center = 'chart.text_pos_center'
      if (legend.hPosition !== 'center') vertical.center = 'chart.text_pos_center'
      const fields: Field[] = [fontSize, fontColor]
      const controls = definition.propertyInner['legend-selector']
      if (controls?.includes('hPosition') && controls.includes('vPosition')) {
        // The native selector excludes centre/centre. One vote represents an actual position.
        if (
          Object.hasOwn(horizontal, legend.hPosition) &&
          Object.hasOwn(vertical, legend.vPosition)
        )
          fields.push(['hPosition', 'chart.text_position', 'legendPosition'])
      } else {
        fields.push(
          ['hPosition', 'chart.text_h_position', 'choice', undefined, undefined, horizontal],
          ['vPosition', 'chart.text_v_position', 'choice', undefined, undefined, vertical]
        )
      }
      if (definition.legendCapabilities?.orient)
        fields.push([
          'orient',
          'chart.orient',
          'choice',
          undefined,
          undefined,
          {
            horizontal: 'chart.horizontal',
            vertical: 'chart.vertical'
          }
        ])
      const legendType = definition.legendCapabilities?.type
      if (
        legendType !== 'continuous' &&
        (legendType !== 'dynamic' || view.extColor?.[0]?.groupType === 'd')
      ) {
        fields.push(['icon', 'chart.icon', 'choice', undefined, undefined, symbols])
        // Some renderers scale the native marker size. Only compare sizes for matching renderers.
        if (legend.size >= 4 && legend.size <= 20 && legend.size % 2 === 0)
          add(
            'view',
            'customStyle.legend',
            'chart.legend',
            [['size', 'chart.size', 'size', 'icon']],
            'legend-selector',
            true
          )
      }
      add('view', 'customStyle.legend', 'chart.legend', fields, 'legend-selector')
    }
  }
  const labelConfig = attr?.label
  if (labelConfig && definition.properties.includes('label-selector')) {
    add('view', 'customAttr.label', 'chart.label', [['show', 'chart.show', 'switch']])
    if (labelConfig.show) {
      const fields = view.senior?.threshold?.enable ? [fontSize] : [fontSize, fontColor]
      const controls = definition.propertyInner['label-selector'] || []
      if (controls.includes('seriesLabelFormatter')) {
        // A chart votes once for each visual role. Independently styled series do not
        // set a common label convention merely because a chart contains more measures.
        const rows = labelConfig.seriesLabelFormatter || []
        const dual = definition.properties.includes('dual-y-axis-selector')
        const axes = dual ? (['yAxis', 'yAxisExt'] as const) : (['yAxis'] as const)
        for (const axis of axes) {
          const bound = view[axis] || []
          if (bound.length !== 1) continue
          const matches = rows.filter(
            row =>
              String(row.id) === String(bound[0].id) &&
              (!dual || row.seriesId === bound[0].id + '-' + axis || row.axisType === axis)
          )
          if (matches.length !== 1 || !matches[0].show) continue
          const role = axis === 'yAxisExt' ? 'view.secondaryLabel.' : 'view.customAttr.label.'
          add(
            'view',
            'customAttr.label.seriesLabelFormatter.' + rows.indexOf(matches[0]),
            axis === 'yAxisExt' ? 'chart.right_axis' : 'chart.label',
            fields.map(([field, title, kind]) => [
              field,
              title,
              kind,
              'seriesLabelFormatter',
              role + field
            ]),
            'label-selector'
          )
        }
      } else {
        const showsText = !['bar-group', 'gauge'].includes(view.type) || labelConfig.childrenShow
        // Pie and treemap render the joined enabled parts. With all parts off the text is empty.
        const hasParts =
          !controls.includes('showDimension') ||
          labelConfig.showDimension ||
          labelConfig.showQuota ||
          labelConfig.showProportion
        if (showsText && hasParts)
          add('view', 'customAttr.label', 'chart.label', fields, 'label-selector')
      }
    }
  }
  add(
    'view',
    'customAttr.tooltip',
    'chart.tooltip',
    [['show', 'chart.show', 'switch']],
    'tooltip-selector'
  )
  if (attr?.tooltip?.show) {
    add(
      'view',
      'customAttr.tooltip',
      'chart.tooltip',
      [fontSize, fontColor, ['backgroundColor', 'visualization.background_color', 'color']],
      'tooltip-selector'
    )
  }
  for (const key of ['xAxis', 'yAxis', 'yAxisExt'] as const) {
    const axis = style?.[key]
    if (!axis) continue
    const selector: EditorProperty =
      key === 'xAxis'
        ? 'x-axis-selector'
        : key === 'yAxisExt' || definition.properties.includes('dual-y-axis-selector')
        ? 'dual-y-axis-selector'
        : 'y-axis-selector'
    if (!definition.properties.includes(selector)) continue
    const bidirectional = view.type === 'bidirectional-bar'
    const transposed = bidirectional && attr?.basicStyle?.layout === 'horizontal'
    // The symmetric bar keeps the category axis in xAxis when it swaps the physical axes.
    // Its second value axis and a mixed chart's right value axis have different roles.
    let displayAxis: string = key
    if (key === 'yAxisExt' && bidirectional)
      displayAxis = transposed ? 'xAxisSecondary' : 'yAxisSecondary'
    else if (transposed) displayAxis = key === 'xAxis' ? 'yAxis' : 'xAxis'
    const label =
      key === 'yAxisExt'
        ? bidirectional
          ? 'chart.drag_block_value_axis_ext'
          : 'chart.right_axis'
        : displayAxis === 'xAxis'
        ? 'chart.x_axis'
        : 'chart.y_axis'
    const base = 'customStyle.' + key
    function axisFields(
      part: string,
      fields: Field[],
      effectiveColor?: { axis: ChartAxisStyle; value: string }
    ) {
      const path = part ? '.' + part : ''
      const canonical = 'view.customStyle.' + displayAxis + path + '.'
      add(
        'view',
        base + path,
        label,
        fields.map(([field, title, kind, registered]) => [
          field,
          title,
          kind,
          registered,
          canonical + field
        ]),
        selector,
        false,
        effectiveColor
      )
    }
    // A mixed chart couples both Y-axis switches in its editor; one scalar cannot toggle them together.
    if (selector !== 'dual-y-axis-selector')
      axisFields('', [['show', 'chart.show', 'switch', 'axisLine']])
    const shown = key === 'yAxisExt' && bidirectional ? style.yAxis?.show : axis.show
    if (!shown || (key === 'yAxisExt' && !view.yAxisExt?.length)) continue
    axisFields('axisLine', [['show', 'chart.axis_show', 'switch', 'axisLine']])
    axisFields('splitLine', [['show', 'chart.grid_show', 'switch', 'splitLine']])
    axisFields('axisLabel', [['show', 'chart.axis_label_show', 'switch', 'axisLabel']])
    if (axis.axisLabel?.show) {
      const fields: Field[] = [
        ['fontSize', 'chart.axis_label_fontsize', 'fontSize', 'axisLabel'],
        ['color', 'chart.axis_label_color', 'color', 'axisLabel']
      ]
      if (Math.abs(axis.axisLabel.rotate) <= 90)
        fields.push(['rotate', 'chart.axis_label_rotate', 'angle', 'axisLabel'])
      if (selector === 'dual-y-axis-selector')
        fields.push(['showTick', 'chart.axis_tick_show', 'switch', 'axisLabel'])
      axisFields('axisLabel', fields)
    }
    if (axis.name?.trim()) {
      axisFields('', [['nameShow', 'chart.axis_nameShow', 'switch', 'name']])
      if (axis.nameShow)
        axisFields('', [
          ['fontSize', 'chart.axis_name_fontsize', 'fontSize'],
          ['color', 'chart.axis_name_color', 'color']
        ])
    }
    if (axis.axisLine?.show) {
      axisFields('axisLine.lineStyle', [
        ['width', 'chart.axis_width', 'size', 'axisLine'],
        ['style', 'chart.axis_type', 'line', 'axisLine']
      ])
      if (axis.axisLine.lineStyle && definition.library === 'g2')
        axisFields('axisLine.lineStyle', [['color', 'chart.axis_color', 'color', 'axisLine']], {
          axis,
          value: resolveAxisLineColor(attr, axis)
        })
    }
    if (axis.splitLine?.show)
      axisFields('splitLine.lineStyle', [
        ['width', 'chart.grid_width', 'size', 'splitLine'],
        ['style', 'chart.grid_type', 'line', 'splitLine'],
        ['color', 'chart.grid_color', 'color', 'splitLine']
      ])
  }
  const basic = attr?.basicStyle
  if (basic) {
    const dual = definition.properties.includes('dual-basic-style-selector')
    const selector = dual ? 'dual-basic-style-selector' : 'basic-style-selector'
    const table = definition.properties.includes('table-cell-selector')
    const fields: Field[] = [
      ['alpha', 'chart.not_alpha', 'percent', 'alpha', table ? 'table.opacity' : undefined],
      ['lineSmooth', 'chart.line_smooth', 'switch']
    ]
    // Compare palettes only when colors identify categories. A candlestick, waterfall,
    // numerical heatmap or map uses colors to encode different business meanings.
    if (hasInspectionCategoryPalette(view, definition) && !basic.seriesColor?.length)
      fields.push(['colors', 'chart.color_case', 'palette'])
    if (basic.lineWidth >= 0 && basic.lineWidth <= 10)
      fields.push(['lineWidth', 'chart.line_width', 'spacing'])
    if (basic.lineSymbolSize >= 0 && basic.lineSymbolSize <= 20)
      fields.push(['lineSymbolSize', 'chart.line_symbol_size', 'spacing'])
    if (basic.lineSymbolSize > 0)
      fields.push(['lineSymbol', 'chart.line_symbol', 'choice', undefined, undefined, symbols])
    if (view.type !== 'chart-mix-dual-line') {
      fields.push(
        ['gradient', 'chart.gradient', 'switch'],
        [
          'radiusColumnBar',
          'chart.radiusColumnBar',
          'choice',
          undefined,
          undefined,
          {
            rightAngle: 'chart.rightAngle',
            roundAngle: 'chart.roundAngle'
          }
        ]
      )
      if (basic.columnWidthRatio >= 1)
        fields.push(['columnWidthRatio', 'chart.column_width_ratio', 'percent'])
    }
    add('view', 'customAttr.basicStyle', 'chart.basic_style', fields, selector)
    if (dual) {
      add(
        'view',
        'customAttr.basicStyle',
        'chart.right_axis',
        [['subAlpha', 'chart.not_alpha', 'percent', 'alpha']],
        selector
      )
      if (view.type === 'chart-mix-dual-line') {
        const left: Field[] = [['leftLineSmooth', 'chart.line_smooth', 'switch', 'lineSmooth']]
        if (basic.leftLineWidth >= 0 && basic.leftLineWidth <= 10)
          left.push(['leftLineWidth', 'chart.line_width', 'spacing', 'lineWidth'])
        if (basic.leftLineSymbolSize >= 0 && basic.leftLineSymbolSize <= 20)
          left.push(['leftLineSymbolSize', 'chart.line_symbol_size', 'spacing', 'lineSymbolSize'])
        if (basic.leftLineSymbolSize > 0)
          left.push([
            'leftLineSymbol',
            'chart.line_symbol',
            'choice',
            'lineSymbol',
            undefined,
            symbols
          ])
        add('view', 'customAttr.basicStyle', 'chart.left_axis', left, selector)
      }
    }
  }
  if (style?.misc && definition.properties.includes('misc-style-selector')) {
    const fields: Field[] = [
      ['showName', 'chart.show_name', 'switch'],
      ['axisColor', 'chart.grid_color', 'color']
    ]
    if (style.misc.showName) fields.push(fontSize, fontColor)
    add('view', 'customStyle.misc', 'chart.chart_radar', fields, 'misc-style-selector')
  }
  const indicator = attr?.indicator
  if (indicator?.show) {
    const hasThreshold =
      view.senior?.threshold?.enable && view.senior.threshold.labelThreshold?.length
    const visible = hasThreshold ? textFields.filter(([field]) => field !== 'color') : textFields
    add(
      'view',
      'customAttr.indicator',
      'chart.indicator_value',
      visible,
      'indicator-value-selector'
    )
    if (indicator.suffixEnable && indicator.suffix?.trim())
      add(
        'view',
        'customAttr.indicator',
        'chart.indicator_suffix',
        [
          ['suffixColor', 'chart.text_color', 'color', 'color'],
          ['suffixFontSize', 'chart.font_size', 'fontSize', 'fontSize'],
          ['suffixFontFamily', 'chart.font_family', 'font', 'fontFamily'],
          ['suffixLetterSpace', 'chart.letter_space', 'spacing', 'letterSpace'],
          ['suffixIsBolder', 'chart.bolder', 'switch', 'isBolder'],
          ['suffixIsItalic', 'chart.italic', 'switch', 'isItalic'],
          ['suffixFontShadow', 'chart.font_shadow', 'switch', 'fontShadow']
        ],
        'indicator-value-selector'
      )
  }
  if (attr?.indicatorName?.show)
    add('view', 'customAttr.indicatorName', 'chart.name', textFields, 'indicator-name-selector')

  const center = attr?.centerContent
  if (center?.show && basic?.innerRadius > 0) {
    const fields: Field[] = textFields
      .filter(([field]) => field !== 'hPosition')
      .map(([field, label, kind]) => [field, label, kind, 'all'])
    if (center.title?.trim())
      add(
        'view',
        'customAttr.centerContent.titleStyle',
        'chart.title',
        fields,
        'center-content-selector'
      )
    if (center.contentType !== 'custom' || center.content?.trim())
      add(
        'view',
        'customAttr.centerContent.contentStyle',
        'chart.center_content',
        fields,
        'center-content-selector'
      )
    if (center.suffixEnable && center.suffix?.trim())
      add(
        'view',
        'customAttr.centerContent.suffixStyle',
        'chart.indicator_suffix',
        fields,
        'center-content-selector'
      )
  }
  const header = attr?.tableHeader
  const headerVisible = header && (view.type === 'table-pivot' || header.showTableHeader !== false)
  if (headerVisible) {
    add(
      'view',
      'customAttr.tableHeader',
      'chart.table_header',
      [
        ['tableTitleFontSize', 'chart.font_size', 'fontSize'],
        ['tableHeaderFontColor', 'chart.text_color', 'color'],
        ['tableHeaderBgColor', 'visualization.background_color', 'color'],
        ['isBolder', 'chart.bolder', 'switch', 'tableTitleFontSize'],
        ['isItalic', 'chart.italic', 'switch', 'tableTitleFontSize'],
        ['tableHeaderAlign', 'chart.table_header_align', 'align'],
        ['tableTitleHeight', 'chart.table_title_height', 'size'],
        ['showHorizonBorder', 'chart.table_header_show_horizon_border', 'switch'],
        ['showVerticalBorder', 'chart.table_header_show_vertical_border', 'switch']
      ],
      'table-header-selector'
    )
    if (view.type === 'table-pivot') {
      // Pivot row and corner headers have separate controls, fonts and fills in the S2 renderer.
      for (const [role, label] of [
        ['Col', 'chart.colBackgroundColor'],
        ['Corner', 'chart.cornerBackgroundColor']
      ]) {
        add(
          'view',
          'customAttr.tableHeader',
          label,
          [
            ['tableTitle' + role + 'FontSize', 'chart.font_size', 'fontSize', 'tableTitleFontSize'],
            [
              'tableHeader' + role + 'FontColor',
              'chart.text_color',
              'color',
              'tableHeaderFontColor'
            ],
            [
              'tableHeader' + role + 'BgColor',
              'visualization.background_color',
              'color',
              'tableHeaderBgColor'
            ],
            ['is' + role + 'Bolder', 'chart.bolder', 'switch', 'tableTitleFontSize'],
            ['is' + role + 'Italic', 'chart.italic', 'switch', 'tableTitleFontSize'],
            [
              'tableHeader' + role + 'Align',
              'chart.table_header_align',
              'align',
              'tableHeaderAlign'
            ]
          ],
          'table-header-selector'
        )
      }
    }
  }
  const cell = attr?.tableCell
  if (cell) {
    const fields: Field[] = [
      ['tableItemHeight', 'chart.table_item_height', 'size'],
      ['tableItemAlign', 'chart.table_item_align', 'align'],
      ['showHorizonBorder', 'chart.table_cell_show_horizon_border', 'switch'],
      ['showVerticalBorder', 'chart.table_cell_show_vertical_border', 'switch']
    ]
    if (!view.senior?.threshold?.enable) {
      fields.push(
        ['tableItemFontSize', 'chart.font_size', 'fontSize'],
        ['tableFontColor', 'chart.text_color', 'color'],
        ['isBolder', 'chart.bolder', 'switch', 'tableItemFontSize'],
        ['isItalic', 'chart.italic', 'switch', 'tableItemFontSize'],
        ['tableItemBgColor', 'visualization.background_color', 'color']
      )
      if (!cell.mergeCells) {
        fields.push(['enableTableCrossBG', 'chart.stripe', 'switch'])
        if (cell.enableTableCrossBG) fields.push(['tableItemSubBgColor', 'chart.stripe', 'color'])
      }
    }
    add('view', 'customAttr.tableCell', 'chart.table_cell', fields, 'table-cell-selector')
    if (
      cell.showHorizonBorder ||
      cell.showVerticalBorder ||
      (headerVisible && (header.showHorizonBorder || header.showVerticalBorder))
    )
      add(
        'view',
        'customAttr.basicStyle',
        'chart.table_cell',
        [['tableBorderColor', 'chart.table_border_color', 'color']],
        'basic-style-selector'
      )
  }
}
