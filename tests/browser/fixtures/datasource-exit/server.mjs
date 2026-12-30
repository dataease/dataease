import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";
import path from "node:path";

const root = fileURLToPath(new URL(".", import.meta.url));
const frontend = path.resolve(root, "../../../../core/core-frontend");
const require = createRequire(path.join(frontend, "package.json"));
const { createServer } = await import(require.resolve("vite"));
const { default: vue } = await import(require.resolve("@vitejs/plugin-vue"));
const { default: svgLoader } = await import(require.resolve("vite-svg-loader"));
const bridge = path.join(root, "bridge.js");
const icon = path.join(root, "icon.js");
const empty = path.join(root, "empty.js");
const sheetTabs = path.join(
  frontend,
  "src/views/visualized/data/datasource/SheetTabs.vue"
);
const modules = path.join(frontend, "node_modules");

const server = await createServer({
  configFile: false,
  root,
  cacheDir: path.resolve(root, "../../output/datasource-exit-vite"),
  plugins: [vue(), svgLoader({ svgo: false, defaultImport: "component" })],
  optimizeDeps: {
    noDiscovery: true,
    include: ["vue", "element-plus-secondary", "lodash-es", "js-base64"],
  },
  css: {
    preprocessorOptions: {
      less: {
        javascriptEnabled: true,
        additionalData: `@import "${path.join(
          frontend,
          "src/style/variable.less"
        )}";`,
      },
    },
  },
  resolve: {
    alias: [
      // 真实组件保留：数据源抽屉、远程 Excel 详情、传输设置、字段映射、页签与选项表。
      {
        find: /^@\/views\/visualized\/data\/datasource\/SheetTabs\.vue$/,
        replacement: sheetTabs,
      },
      {
        find: /^@\/views\/visualized\/data\/datasource\/form\/option$/,
        replacement: path.join(
          frontend,
          "src/views/visualized/data/datasource/form/option.ts"
        ),
      },
      // 合成边界：网络、消息、缓存、路由和无障碍定时器/上传/非远程表单组件。
      { find: /^@\/api\/datasource$/, replacement: bridge },
      { find: /^@\/hooks\/web\/useI18n$/, replacement: bridge },
      { find: /^@\/hooks\/web\/useEmitt$/, replacement: bridge },
      { find: /^@\/hooks\/web\/useCache$/, replacement: bridge },
      { find: /^@\/store\/modules\/app$/, replacement: bridge },
      { find: /^@\/utils\/ModelUtil$/, replacement: bridge },
      { find: /^@\/utils\/propTypes$/, replacement: bridge },
      { find: /^@\/utils\/utils$/, replacement: bridge },
      { find: /^@\/utils\/treeSortUtils$/, replacement: bridge },
      { find: /^@\/utils\/attr$/, replacement: bridge },
      { find: /^@\/components\/icon-group\/field-list$/, replacement: bridge },
      {
        find: /^@\/components\/icon-group\/datasource-list$/,
        replacement: bridge,
      },
      { find: /^mathjs$/, replacement: bridge },
      { find: /^vue-router_2$/, replacement: bridge },
      { find: /^vue-uuid$/, replacement: bridge },
      {
        find: /@\/components\/icon-custom(\/src\/Icon\.vue)?$/,
        replacement: icon,
      },
      { find: /@\/components\/(plugin|custom-password)$/, replacement: empty },
      { find: /@\/components\/cron\/src\/Cron\.vue$/, replacement: empty },
      { find: /@\/components\/cron\/src\/validation$/, replacement: bridge },
      {
        find: /@\/views\/visualized\/data\/datasource\/(FinishPage\.vue|form\/(CreatDsGroup|DsTypeList|EditorDetail|ExcelDetail)\.vue)$/,
        replacement: empty,
      },
      {
        find: /@\/views\/component\/plugins-handler\/DsCategoryHandler\.vue$/,
        replacement: empty,
      },
      { find: /^@\//, replacement: path.join(frontend, "src/") },
      {
        find: /^vue$/,
        replacement: path.join(modules, "vue/dist/vue.esm-bundler.js"),
      },
      { find: /^lodash-es$/, replacement: path.join(modules, "lodash-es") },
      { find: /^js-base64$/, replacement: path.join(modules, "js-base64") },
      {
        find: /^element-plus-secondary/,
        replacement: path.join(modules, "element-plus-secondary"),
      },
    ],
  },
  server: {
    host: "127.0.0.1",
    port: 4205,
    strictPort: true,
    fs: { allow: [root, frontend] },
  },
});

await server.listen();
for (const signal of ["SIGINT", "SIGTERM"]) {
  process.on(signal, async () => {
    await server.close();
    process.exit();
  });
}
