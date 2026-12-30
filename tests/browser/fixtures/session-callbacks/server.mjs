import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";
import path from "node:path";
const dir = fileURLToPath(new URL(".", import.meta.url));
const root = path.resolve(dir, "../../../../core/core-frontend");
const require = createRequire(path.join(root, "package.json"));
const { createServer } = await import(require.resolve("vite"));
const { default: vue } = await import(require.resolve("@vitejs/plugin-vue"));
const port = Number(process.env.DE_CALLBACK_PORT || 4286);
const bridge = path.join(dir, "bridge.mjs");
const ids = [
  "@/utils/loading",
  "@/utils/errorToastDedupe",
  "@/store/modules/permission",
  "@/store/modules/embedded",
  "@/store/modules/link",
  "@/plugins/vue-i18n/instance",
  "@/hooks/web/useI18n",
  "@/router",
  "@/utils/loginRedirect",
  "@/utils/configRequestCache",
  "@/utils/resourceImageCache",
  "@/utils/platformBinding",
  "@/hooks/web/useLocale",
  "@/utils/languageSwitch",
  "element-plus-secondary",
  "./locale",
  "./hmac",
  "@/utils/utils",
  "@/utils/locale",
  "@/utils/logout",
  "@/utils/bindingFailure",
  "@/utils/oauth2Login",
  "@/components/icon-custom",
  "@element-plus/icons-vue",
  "vant",
  "./PlatformClient",
  /^\.\/(BindingCallback|QrcodeLdap|Oidc|Oauth2|Saml2|Cas|QrTab|MfaStep|PlatformError)\.vue$/,
];
const server = await createServer({
  root,
  configFile: false,
  publicDir: false,
  envFile: false,
  cacheDir: path.join(dir, "node_modules/.vite-" + port),
  define: { "import.meta.env.VITE_API_BASEPATH": '"/fixture"' },
  resolve: {
    dedupe: ["vue"],
    alias: [
      ...ids.map((find) => ({ find, replacement: bridge })),
      { find: "@", replacement: path.join(root, "src") },
    ],
  },
  plugins: [
    vue(),
    {
      name: "isolated-callbacks",
      configureServer(server) {
        server.middlewares.use((req, res, next) => {
          if (req.url === "/" || req.url.startsWith("/casbi/")) {
            res.setHeader("Content-Type", "text/html");
            res.end(
              '<div id="app"></div><script type="module" src="/@fs/' +
                path.join(dir, "main.mjs") +
                '"></script>'
            );
          } else if (req.url === "/fixture/sysParameter/requestTimeOut")
            res.end('{"code":0,"data":60}');
          else if (req.url === "/fixture/setting/authentication/status")
            res.end('{"code":0,"data":[]}');
          else if (req.url.startsWith("/fixture/")) {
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
      "vue",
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
    hmr: false,
    fs: { allow: [root, dir] },
  },
});
await server.listen();
for (const signal of ["SIGINT", "SIGTERM"])
  process.on(signal, async () => {
    await server.close();
    process.exit();
  });
