import { h } from "vue";

// 夹具保留真实图标容器；数据源抽屉、包装表单与远程 Excel 编辑页使用真实产品组件。
export const Icon = (_props, { slots }) =>
  h("div", { class: "svg-container svg-icon fixture-icon" }, slots.default?.());
export default Icon;
