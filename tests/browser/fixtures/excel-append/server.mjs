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

const server = await createServer({
  configFile: false,
  root,
  cacheDir: path.resolve(root, "../../output/excel-append-vite"),
  plugins: [vue(), svgLoader({ svgo: false, defaultImport: "component" })],
  optimizeDeps: {
    noDiscovery: true,
    include: ["vue", "element-plus-secondary"],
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
      { find: "@/api/datasource", replacement: bridge },
      { find: "@/hooks/web/useI18n", replacement: bridge },
      {
        find: "@/components/icon-custom",
        replacement: icon,
      },
      { find: "@/components/icon-custom/src/Icon.vue", replacement: icon },
      {
        find: "excel-append",
        replacement: path.join(
          frontend,
          "src/views/visualized/data/datasource/form/ExcelAppend.vue"
        ),
      },
      { find: "@", replacement: path.join(frontend, "src") },
      {
        find: "vue",
        replacement: path.join(
          frontend,
          "node_modules/vue/dist/vue.esm-bundler.js"
        ),
      },
      {
        find: "element-plus-secondary",
        replacement: path.join(frontend, "node_modules/element-plus-secondary"),
      },
    ],
  },
  server: {
    host: "127.0.0.1",
    port: 4201,
    strictPort: true,
    fs: { allow: [root, frontend] },
  },
});

await server.listen();
for (const signal of ["SIGINT", "SIGTERM"])
  process.on(signal, async () => {
    await server.close();
    process.exit();
  });
