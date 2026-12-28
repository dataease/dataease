import path from "node:path";
import { fileURLToPath } from "node:url";
import { createRequire } from "node:module";
const dir = fileURLToPath(new URL(".", import.meta.url));
const root = path.resolve(dir, "../../../../core/core-frontend");
const require = createRequire(path.join(root, "package.json"));
const { createServer } = await import(require.resolve("vite"));
const port = Number(process.env.DE_REFRESH_PORT || 4271);
const bridge = path.join(dir, "bridge.mjs");
const ids = [
  "@/utils/loading",
  "@/utils/errorToastDedupe",
  "@/store/modules/permission",
  "@/store/modules/interactive",
  "@/plugins/vue-i18n/instance",
  "@/hooks/web/useI18n",
  "@/router",
  "@/utils/configRequestCache",
  "@/utils/resourceImageCache",
  "@/utils/platformBinding",
  "@/store/modules/locale",
  "@/plugins/vue-i18n/helper",
  "@/plugins/vue-i18n/loader",
  /^@\/plugins\/vue-i18n$/,
  "@/utils/languageSwitch",
  "element-plus-secondary",
  "./locale",
];
const server = await createServer({
  root,
  publicDir: false,
  envFile: false,
  configFile: false,
  cacheDir: path.join(dir, "node_modules/.vite-" + port),
  define: { "import.meta.env.VITE_API_BASEPATH": '"/fixture"' },
  resolve: {
    alias: [
      ...ids.map((find) => ({ find, replacement: bridge })),
      { find: "@", replacement: path.join(root, "src") },
    ],
  },
  plugins: [
    {
      name: "isolated-refresh",
      configureServer(server) {
        server.middlewares.use((req, res, next) => {
          if (["/", "/second/", "/mobile.html"].includes(req.url)) {
            res.setHeader("Content-Type", "text/html");
            res.end("<html></html>");
          } else if (req.url === "/fixture/sysParameter/requestTimeOut") {
            res.end('{"code":0,"data":60}');
          } else if (req.url === "/fixture/xpackModel") {
            res.setHeader("Content-Type", "application/json");
            res.end('{"code":0,"data":false}');
          } else if (req.url.startsWith("/fixture/")) {
            res.statusCode = 404;
            res.end();
          } else next();
        });
      },
    },
  ],
  optimizeDeps: {
    entries: [],
    include: [
      "dompurify",
      "lodash-es",
      "dingtalk-jsapi",
      "node-forge",
      "pinia",
      "axios",
      "qs",
      "crypto-js/crypto-js",
      "vue-uuid",
      "web-storage-cache",
    ],
  },
  server: {
    host: "127.0.0.1",
    port,
    strictPort: true,
    allowedHosts: ["refresh-http.test"],
    fs: { allow: [root, dir] },
    hmr: false,
  },
});
await server.listen();
for (const signal of ["SIGINT", "SIGTERM"])
  process.on(signal, async () => {
    await server.close();
    process.exit();
  });
