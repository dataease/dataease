import type { ElDropdown } from 'element-plus-secondary'

export const fieldDropdownPopperOptions: InstanceType<
  typeof ElDropdown
>['$props']['popperOptions'] = {
  modifiers: [
    {
      name: 'matchFieldWidth',
      enabled: true,
      phase: 'beforeRead',
      fn({ state }) {
        // 给完整日期文字和子菜单箭头留足空间，定位时使用同一宽度。
        const width = Math.max(state.rects.reference.width, 240)
        state.rects.popper.width = width
        state.styles.popper = { ...state.styles.popper, width: `${width}px` }
      }
    }
  ]
}
