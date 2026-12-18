import { createApp, h, onMounted, ref } from "vue";
import ElementPlus from "element-plus-secondary";
import zhCn from "element-plus-secondary/es/locale/lang/zh-cn";
import "element-plus-secondary/dist/index.css";
import "@/style/index.less";
import ExcelAppend from "excel-append";

createApp({
  setup() {
    const append = ref();
    onMounted(() => {
      append.value.open(
        { id: "fixture-datasource" },
        { excelLabel: "fixture.xlsx", path: "fixture" }
      );
    });
    return () => h(ExcelAppend, { ref: append });
  },
})
  .use(ElementPlus, { namespace: "ed", locale: zhCn })
  .mount("#app");
