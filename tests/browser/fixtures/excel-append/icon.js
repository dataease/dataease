import { h } from "vue";

// 夹具保留真实图标容器；布局、表格、抽屉及交互使用真实产品组件。
export const Icon = (_props, { slots }) =>
  h("div", { class: "svg-container svg-icon fixture-icon" }, slots.default());
