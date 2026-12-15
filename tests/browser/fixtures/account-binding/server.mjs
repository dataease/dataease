import { createRequire } from "node:module";
import { fileURLToPath } from "node:url";
import path from "node:path";
const root = fileURLToPath(new URL(".", import.meta.url));
const frontend = path.resolve(root, "../../../../core/core-frontend");
const require = createRequire(path.join(frontend, "package.json"));
const { createServer } = await import(require.resolve("vite"));
const { default: svg } = await import(require.resolve("vite-svg-loader"));
const { default: vue } = await import(require.resolve("@vitejs/plugin-vue"));
const bridge = path.join(root, "bridge.js");
const server = await createServer({
  cacheDir: path.join(root, "node_modules/.vite"),
  configFile: false,
  root,
  plugins: [
    vue(),
    svg({ svgo: false }),
    {
      name: "synthetic-sso",
      configureServer(server) {
        server.middlewares.use((req, res, next) => {
          const url = new URL(req.url, "http://127.0.0.1:4203");
          if (
            /^\/(casbi|oidcbi)\/$/.test(url.pathname) &&
            url.searchParams.has("state") &&
            !url.searchParams.has("verified")
          ) {
            res.setHeader("Content-Type", "text/html; charset=utf-8");
            res.end(
              "<h1>模拟企业 SSO 登录页</h1><button onclick=\"location.search += '&verified=1'\">完成模拟认证</button>"
            );
            return;
          }
          next();
        });
      },
    },
  ],
  resolve: {
    alias: [
      { find: /^@\/config\/axios$/, replacement: bridge },
      { find: "./router", replacement: path.join(root, "router.js") },
      ...["app", "permission", "interactive", "appearance", "embedded"].map(
        (name) => ({
          find: `@/store/modules/${name}`,
          replacement: path.join(root, "stores.js"),
        })
      ),
      ...["useNProgress", "usePageLoading", "useLoading"].map((name) => ({
        find: `@/hooks/web/${name}`,
        replacement: bridge,
      })),
      ...[
        "@/components/icon-custom",
        "@/components/custom-password",
        "@/hooks/web/useI18n",
        "@/utils/encryption",
        "@/api/common",
        "@/utils/utils",
      ].map((find) => ({ find, replacement: bridge })),
      {
        find: "@/store/modules/user",
        replacement: path.join(root, "stores.js"),
      },
      {
        find: "@/store/modules/request",
        replacement: path.join(root, "stores.js"),
      },
      { find: "@/api/login", replacement: path.join(root, "login-api.js") },
      { find: "@/router", replacement: path.join(root, "router.js") },
      { find: "@/utils/logout", replacement: path.join(root, "login-api.js") },
      {
        find: "./PlatformClient",
        replacement: path.join(root, "login-api.js"),
      },
      ...[
        "QrcodeLdap",
        "Oidc",
        "Oauth2",
        "Saml2",
        "Cas",
        "QrTab",
        "MfaStep",
        "PlatformError",
      ].map((name) => ({
        find: `./${name}.vue`,
        replacement: path.join(root, "empty.vue"),
      })),
      ...["WecomQr", "DingtalkQr", "LarkQr", "LarksuiteQr"].map((name) => ({
        find: `@/views/component/login/${name}.vue`,
        replacement: path.join(root, "qr.vue"),
      })),
      {
        find: /^@\/views\/component\/login\/(InvalidPwd|SelfModifyPwd)\.vue$/,
        replacement: path.join(root, "empty.vue"),
      },
      {
        find: "vue-router_2",
        replacement: path.join(frontend, "node_modules/vue-router_2"),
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
    port: 4203,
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
