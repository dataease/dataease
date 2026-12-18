import { h } from "vue";

// 夹具仅替换图标边界；布局、表格、抽屉及交互使用真实产品组件。
export const Icon = (_props, { slots }) =>
  h("span", { class: "fixture-icon" }, slots.default());
