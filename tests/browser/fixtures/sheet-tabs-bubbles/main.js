import { createApp, h, ref } from "vue";
import ElementPlus from "element-plus-secondary";
import zhCn from "element-plus-secondary/es/locale/lang/zh-cn";
import "element-plus-secondary/dist/index.css";
import "@/style/index.less";
import SheetTabs from "@/views/visualized/data/datasource/SheetTabs.vue";

createApp({
  setup() {
    const tabs = [
      { label: "订单一, 必填字段校验", value: "Orders" },
      { label: "订单二, 错误列表展示", value: "Second" },
    ];
    const listOnly = location.search === "?list-only";
    const errors = ref(
      listOnly
        ? {
            Orders: [],
            Second: Array.from(
              { length: 30 },
              (_, index) => `第${index + 1}项：required field is empty: 编号`
            ),
          }
        : {
            Orders: ["required field is empty: 编号"],
            Second: [],
          }
    );
    return () =>
      h(
        "div",
        {
          id: "sheet-errors",
          style: "width:440px; padding-top:120px; max-width:100%",
        },
        [
          h(SheetTabs, {
            tabList: tabs,
            activeTab: "Orders",
            errorMap: errors.value,
          }),
        ]
      );
  },
})
  .use(ElementPlus, { locale: zhCn })
  .mount("#sheet-fixture");
