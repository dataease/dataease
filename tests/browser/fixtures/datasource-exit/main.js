import { createApp, h, ref } from "vue";
import ElementPlus, { ElTree } from "element-plus-secondary";
import zhCn from "element-plus-secondary/es/locale/lang/zh-cn";
import "element-plus-secondary/dist/index.css";
import "@/style/index.less";
import DatasourceForm from "@/views/pages/visualized/data/datasource/form/index.vue";

const editor = ref();

window.mountDatasourceForm = (datasource, mode = "edit") => {
  editor.value?.init?.(datasource, null, null, false);
  window.__dsFixture.mode = mode;
};

createApp({
  setup() {
    window.__editor = editor;
    return () => h(DatasourceForm, { ref: editor });
  },
})
  .use(ElementPlus, { namespace: "ed", locale: zhCn })
  .component("el-tree", ElTree)
  .directive("permission", {})
  .mount("#app");
