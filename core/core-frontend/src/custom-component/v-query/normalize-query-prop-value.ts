interface QueryCanvasComponent {
  component: string
  propValue?: any
}

/**
 * 未配置的查询组件历史上会被保存为 propValue: ''，这里在画布加载时统一归一化为数组，
 * 避免各处使用可选链遍历时被空字符串绕过。
 */
export function normalizeQueryPropValue(components: QueryCanvasComponent[]) {
  if (!Array.isArray(components)) return
  components.forEach(component => {
    if (component.component === 'VQuery') {
      if (!Array.isArray(component.propValue)) component.propValue = []
    } else if (component.component === 'Group') {
      normalizeQueryPropValue(component.propValue)
    } else if (component.component === 'DeTabs' && Array.isArray(component.propValue)) {
      component.propValue.forEach(tab => normalizeQueryPropValue(tab?.componentData))
    }
  })
}
