# Playwright 浏览器复现与回归

工具独立于 `core/core-frontend`，不改变前端业务依赖或构建。CLI 用于探索和复现，Playwright Test 用于保存可重复执行的回归。两个工具均为 Apache-2.0 许可，具体版本固定在本目录的 `package.json` 和 `package-lock.json`。

## 安装与自检

需要 Node.js 20+、npm 和本机 Google Chrome。所有命令从仓库根目录执行：

```sh
npm --prefix tests/browser ci
npm --prefix tests/browser run test:smoke
```

自检自动启动仅监听 `127.0.0.1:4188` 的静态页面，验证浏览器启动、页面加载、输入、点击和断言，结束后关闭页面服务。它不连接业务后端，也不代表 DataEase 功能回归通过。端口冲突时可设置 `PLAYWRIGHT_DEMO_PORT`。

默认复用本机 Chrome，不自动下载浏览器。Test 可通过 `PLAYWRIGHT_CHANNEL=msedge` 改用已安装的 Edge。若 CI 使用 Playwright Chromium，先在本目录执行 `npm exec -- playwright install chromium`，再设置 `PLAYWRIGHT_CHANNEL=chromium`。CLI 的浏览器选择独立配置，默认 Chrome，可在 `open` 时指定 `--browser=msedge`。

## 使用 CLI 复现

确保目标开发或测试服务已就绪。本工具不启动 DataEase 后端或执行数据库迁移。

```sh
npm --prefix tests/browser run cli -- -s=tapd-1077724 open http://127.0.0.1:7070
npm --prefix tests/browser run cli -- -s=tapd-1077724 find 登录
npm --prefix tests/browser run cli -- -s=tapd-1077724 snapshot
# 从快照取得目标 ref 后执行 click/fill，或使用稳定的 role/CSS 定位器。
npm --prefix tests/browser run cli -- -s=tapd-1077724 console error
npm --prefix tests/browser run cli -- -s=tapd-1077724 close
```

每条缺陷使用不同的 `-s=` 会话名，所有命令带上同一会话名。`open` 默认无头；需要可视操作时加 `--headed`。CLI 使用独立、非持久化浏览器上下文，不使用个人 Chrome 用户资料。

配置位于 `.playwright/cli.config.json`。快照及控制台等输出写入 `output/cli/`，终端显示文件路径；优先 `find` 或局部 `snapshot`，只读取相关片段。已知操作可合并为一条 `run-code`，只返回必要结果。按需截图，避免每个动作后全页截图；不要把完整快照反复读回上下文。

CLI 自检可使用静态演示页。在一个终端启动：

```sh
npm --prefix tests/browser run demo
```

另一个终端执行：

```sh
npm --prefix tests/browser run cli -- -s=tooling open http://127.0.0.1:4188
npm --prefix tests/browser run cli -- -s=tooling run-code 'async page => { await page.getByLabel("测试内容").fill("CLI 已就绪"); await page.getByRole("button", { name: "显示内容" }).click(); return await page.getByLabel("显示结果").textContent(); }'
npm --prefix tests/browser run cli -- -s=tooling close
```

完成后在演示页终端按 Ctrl-C 停止服务。不要使用 `close-all` 或 `kill-all` 影响其他任务的浏览器。

## 使用 Test 回归

```sh
# 工具自检 + 可选应用冒烟；未设置应用 URL 时明确跳过应用用例。
npm --prefix tests/browser test

# 仅访问已经启动的指定环境，不会自动启动完整产品。
PLAYWRIGHT_BASE_URL=http://127.0.0.1:7070 npm --prefix tests/browser run test:app

# 定向运行、调试及查看报告。
npm --prefix tests/browser test -- --project=tooling
npm --prefix tests/browser run test:smoke -- --headed
npm --prefix tests/browser run report
```

应用冒烟只验证 HTTP 导航、`#app` 挂载及挂载期间未捕获的页面脚本异常，不验证登录成功或任何业务流程。`PLAYWRIGHT_APP_PATH` 可指定入口路径，例如 `/panel.html`。

`playwright.config.mjs` 使用单 worker，默认不重试，CI 重试一次。终端使用 dot 简短报告，HTML 报告保存在 `output/report/` 且不会自动打开。成功用例不保留截图、trace；失败时保留截图及 trace 到 `output/test-results/`，默认不录视频。失败后先查看断言和错误摘要，需要时再查看对应截图、trace。

新增业务回归时，将用例放在 `specs/`，并在配置中为实际项目增加明确的 `testMatch`；不要让应用用例误入工具自检项目。可按缺陷号建立文件，如 `tapd-1077724.spec.mjs`。优先 `getByRole/getByLabel` 等稳定定位，确有必要才给业务组件补 `data-testid`。回归必须包含能在修复前失败、修复后通过的行为断言；纯后端问题优先 Java 定向测试。

## 登录状态和输出

确需复用登录状态时，使用测试账号手动登录并保存到被忽略的 `.auth/`：

```sh
mkdir -p tests/browser/.auth
umask 077
npm --prefix tests/browser run cli -- -s=login open http://127.0.0.1:7070 --headed
# 在独立浏览器中完成登录后保存；路径相对 tests/browser。
npm --prefix tests/browser run cli -- -s=login state-save .auth/local.json
npm --prefix tests/browser run cli -- -s=login close
PLAYWRIGHT_BASE_URL=http://127.0.0.1:7070 PLAYWRIGHT_STORAGE_STATE=.auth/local.json npm --prefix tests/browser run test:app
```

`.auth/`、`output/`、CLI 临时输出、`.env*` 和 `node_modules/` 均被本目录 `.gitignore` 排除；`package-lock.json` 单独纳入版本管理。登录状态、快照、请求详情、截图和 trace 可能包含凭据或业务数据，不提交这些产物，也不要直接把原始内容贴到 TAPD 或公开报告。

## 参考

HMAC 协议回归使用 `playwright.hmac.config.mjs`，夹具仅监听 `127.0.0.1:4197`。需通过 `HMAC_EXCHANGE_FIXTURE_CP` 指定提供合成响应的 Java 夹具 classpath；测试加载实际签名模块，分别在安全上下文和映射至本机的普通 HTTP 域名 hmac-http.test 下，校验跨语言封装互通、签名兼容、缓存及失败拒绝行为。设置 `HMAC_FIXTURE_BUILD_DIR` 可对已生成的独立生产混淆产物运行同一组测试；不连接业务数据库或真实网关。`hmac-errors.spec.mjs` 另加载实际 Axios service，使用合成网关响应验证签名失败提示、拒绝状态及登录/权限/网络错误区分，不替代真实网关验签验证。

- [Playwright CLI](https://playwright.dev/docs/getting-started-cli)
- [Playwright Test 配置](https://playwright.dev/docs/test-configuration)
- [命令行运行测试](https://playwright.dev/docs/test-cli)

## MFA 重复提交回归

```sh
npm --prefix tests/browser test -- --config=playwright.mfa.config.mjs
```

独立配置启动 `127.0.0.1:4190` 的 Vite 组件夹具，加载主工程真实 `MfaStep.vue`、Vue 和 Element Plus，复用主前端已安装依赖，不运行主应用构建插件。测试替换 API、路由、Store 和国际化边界，使用合成挑战与 Token，通过 Playwright 拦截响应并控制返回时机，不连接业务后端。

覆盖一次回车、长按回车、同步连续点击、回车后点击、校验失败后重试、过期挑战拒绝、成功后页面卸载前的防重、移动端成功事件、个人资料绑定及卸载清理。修复前“一次回车”用例实测收到两条请求，修复后应为一条。全局和个人 MFA 策略由后端判定，进入本组件后使用相同提交路径；这里不验证真实全局配置、TOTP、缓存或实际 Token 鉴权。

## 阈值告警接收对象标签字号回归

```sh
npm --prefix tests/browser test -- --config=playwright.threshold-tags.config.mjs
```

独立配置启动 `127.0.0.1:4194` 的组件夹具，加载 V3 真实 `ThresholdWarnForm.vue`、接收人组件和 Element Plus。仅替换候选查询、国际化以及与本次字号检查无关的图标和富文本边界；候选数据均为合成数据，不连接业务后端、不发送或保存告警。

覆盖 1440px 和 960px 视口下的接收人、邮件、飞书群、国际飞书群及 Webhook 选中标签字号，群组下拉候选字号、四项多选、长名称与删除标签。修复前两个用例均在期望 12px、实际 14px 的群组标签断言失败；修复后均通过。这是实际组件的浏览器回归，不代表完整登录、权限、后端群组连接或生产构建已验证。

CLI 可先运行 `node tests/browser/fixtures/threshold-tags/server.mjs`，再从 `tests/browser` 使用独立会话打开上述地址。测试启动器默认要求端口未被占用；确需复用手动启动的本夹具时设置 `THRESHOLD_TAGS_SERVER=1`。

## 预览工作表标签右键回归

```sh
npm --prefix tests/browser test -- --config=playwright.preview-sheet-tab.config.mjs
```

独立配置启动 `127.0.0.1:4192` 的 Vite 夹具，复用主前端已安装的 Univer 和真实预览右键控制器，使用合成工作簿，不连接业务后端。覆盖非标签区域右键不进入控制器、预览标签右键禁用菜单、编辑模式保留菜单、左键切表及销毁重建后的监听清理。该回归验证事件范围与交互行为，不代表完整大屏回归或大数据量性能基准。

## 水印间距回归

```sh
npm --prefix tests/browser test -- --config=playwright.watermark-spacing.config.mjs
```

独立配置不启动应用服务，通过主前端已安装的 TypeScript 提取并执行真实水印 DOM 渲染函数，在浏览器内使用合成容器和水印文字。覆盖单行、单列、极小容器、普通画布和长仪表板的坐标有效性与覆盖范围，不连接业务后端，也不验证用户 API 或整页水印权限。

## div 嵌入插件图标回归

```sh
npm --prefix tests/browser test -- --config=playwright.plugin-icon.config.mjs
```

独立夹具监听 `127.0.0.1:4198`，加载实际 `installDirective` 和 `Icon.vue`，按嵌入入口的共享注册流程挂载 Vue 应用。仅替换无关的交互权限 Store，使用合成 SVG，不连接业务后端。覆盖插件 SVG 显示、更新，以及脚本和事件属性净化。缺少共享净化指令注册时，图标容器为空，显示用例失败。此回归不代表旧插件包的 HMAC 请求兼容性或完整仪表板编辑已验证。

## 多标签页 Token 刷新和助手补读

```sh
npm --prefix tests/browser test -- --config=playwright.refresh.config.mjs
```

隔离夹具默认监听 `127.0.0.1:4271`，可用 `DE_REFRESH_PORT` 指定独立端口。同一浏览器上下文中的多个页面运行实际 Axios 拦截器、登录缓存、Pinia、签名模块、ShareProxy 和助手恢复逻辑。合成网关按请求方法和最终路径校验签名，HTTP 业务响应、登录跳转及 STOMP 传输由夹具模拟。普通 HTTP 用例把 refresh-http.test 映射到本机，无需业务账号。

检查每轮刷新次数、业务提交次数、等待请求能否完成或单独取消、旧响应乱序、关闭接管、重新登录、代理变化和存储异常。助手用例检查同一执行按原游标补收、重新订阅和拒绝路径。嵌入用例使用 DIV 宿主的 baseUrl 和凭证设置、同源及跨站 iframe。未连接真实网关、模型或宿主应用，未验证密码输入框、SSO 或新旧版本页面混用。

双页失效用例按顺序返回 401 或未分类的 80001，并模拟共享刷新被拒绝及凭证清理延迟。检查等待页只重置本页状态并跳转一次，主动退出、重新登录和网络故障均不触发补跳。

用 `npm --prefix tests/browser test -- --config=playwright.refresh.config.mjs auth-refresh.spec.mjs --grep "license modes"` 单独检查无许可登录、桌面模式有无历史登录缓存、恢复许可后重新登录，以及刷新成功返回 `exp=0` 时两个页面的保存请求。用例模拟模式接口和凭证有效期，不修改真实许可证，也不启动桌面客户端。

分享用例覆盖标准链接、移动端 PC 分享入口及带分享凭证的预览。移动端进入 PC 分享页面时仍能用普通登录加载用户资料。分享验证和取数不参与普通续签。链接失效后重新加载验证，预览凭证失效时直接拒绝请求，保留普通登录。

嵌入身份和对应插件不参与普通登录续签。用例分别让嵌入页和普通页先发请求，检查两边独立完成，嵌入业务不自动附带普通登录凭证和代理头。DIV 用例通过实际的 `setUser()` 加载不同用户的模拟资料，检查普通登录刷新期间的保存只发送一次、共享用户资料保持不变，以及迟到的资料响应不会覆盖新的嵌入身份。

保留一个 `@known-embedded` 用例，记录基线 `a6a65fe5b5` 和当前实现均存在的行为。嵌入接口返回 HTTP 200 且带未分类业务码 80001 时会清除普通登录。默认执行该用例并用 Playwright `test.fail` 标记已知断言，修复后意外通过会提示移除标记。严格复现可运行以下命令，当前预期有一项失败。

```sh
STRICT_EMBEDDED=1 npm --prefix tests/browser test -- --config=playwright.refresh.config.mjs --grep @known-embedded
```

## 第三方登录与退出代理的跨页回归

```sh
npm --prefix tests/browser test -- --config=playwright.session-callbacks.config.mjs
```

独立夹具默认监听 `127.0.0.1:4286`，可用 `DE_CALLBACK_PORT` 更换端口。测试运行桌面端和移动端的登录回调组件、退出代理组件、Pinia 和 Axios，模拟签名等待、HTTP 响应、路由与登出。检查另一页重新登录后，旧回调不能清除新会话或恢复旧代理，同时验证当前会话的正常失败处理。无需真实 SSO 账号。

## 插件 Axios 兼容回归

```sh
npm --prefix tests/browser test -- --config=playwright.plugin-axios.config.mjs
```

夹具监听 `127.0.0.1:4196`，加载实际插件 Axios 适配层及 HMAC V2 客户端，通过合成 RSA-OAEP/AES-GCM 密钥信封和独立的服务端 HMAC 计算验证请求签名。认证 Store、刷新与提示边界使用合成状态，不连接业务后端。覆盖旧插件拦截器之后签名、响应结构、CAS/OIDC 路径、div 嵌入和代理/分享上下文、绝对地址与嵌套实例、HMAC 关闭及初始化失败、外部地址隔离、上传/Blob、自定义 adapter 和取消。该回归不替代实际部署后的完整登录刷新及全部第三方插件兼容验证。

## 到期自助改密入口

```sh
npm --prefix tests/browser test -- --config=playwright.self-modify-pwd.config.mjs
```

夹具监听 `127.0.0.1:4199`，加载真实桌面登录页、`SelfModifyPwd.vue`、Element Plus 和 SVG，替换认证响应、路由、Store 与平台登录边界，使用合成账号数据。覆盖资格分流、帮助状态、MFA 后的新密码弹框、确认密码校验、重复提交拦截、保存后返回登录且不写 Token、不跳转，以及弹框取消、右上角关闭/超时取消、两个阶段的失效页面与手动返回登录、迟到响应凭证回收和迟到保存成功提示。后端验证另见私有 XPack 的 MFA 回归；此夹具不连接业务数据库，也不执行真实 RSA 或真实登录。截图保存在被忽略的 `output/self-modify-pwd.png` 和 `output/self-modify-pwd-unavailable.png`，改密授权失效页为 `output/self-modify-pwd-expired.png`。

### 完全无操作的真实时间超时验收

同一配置中的 `real-time idle deadlines automatically show both expiry pages without any interaction` 用两个独立浏览器上下文分别进入空白 MFA 表单和空白新密码表单。该用例不安装或快进浏览器时钟，分别等待实际 300 秒、120 秒截止时间；进入目标表单后不执行点击、输入、焦点操作、导航或主动接口触发，自动取消请求由组件自己的定时器产生。用例约需 5 分钟，输出 `REAL_IDLE_TIMEOUTS` 的阶段开始、截止及观察时间，并保留 `output/self-modify-idle-mfa-expired.png` 与 `output/self-modify-idle-password-expired.png`。其他用例仍使用虚拟时钟加速边界回归。

本次完整执行结果：15/15 浏览器用例通过，真实空白等待观察到 MFA 阶段 300.486 秒、新密码阶段 120.333 秒后自动显示对应失效页。两者均不主动返回登录表单，需用户点击“返回登录”。没有修改浏览器时钟或在等待期间执行产品交互。

### MFA 验证后的新密码弹框

MFA 验证成功后使用 `SelfModifyPwd.vue` 内的 Element Plus 弹框设置新密码，背景恢复为禁用的登录表单。弹框显示验证完成步骤、身份已验证提示及密码规则，并提供取消、关闭和保存新密码操作；不允许点击蒙层关闭。取消或关闭后返回登录并撤销整个改密流程；授权超时自动关闭弹框并显示原有改密失效页。定向回归覆盖弹框内容、背景不可编辑、取消及右上角关闭撤销、重复提交、保存后重新登录和超时/迟到响应。

当前弹框截图：`output/self-modify-pwd-password-dialog.png`；本次弹框、取消、保存和真实时间超时整组回归共 15/15 通过。

## 账号绑定与本地登录范围

```sh
npm --prefix tests/browser test -- --config=playwright.account-binding.config.mjs
```

独立夹具监听 `127.0.0.1:4203`，加载实际账号绑定组件、登录页、登录与用户中心回调组件、真实权限路由守卫、路径隔离缓存、会话刷新拦截器、绑定 API 封装和基础设置编辑器。网络响应、加密和外部身份源使用合成边界；办公平台二维码使用保留真实组件入参的替身，不加载平台远程 SDK。覆盖本地密码验证后直接跳转 CAS/OIDC/OAuth2、回调后显式确认绑定、LDAP 验证成功或冲突时直接展示验证结果且不重复请求预览、跨页回调后恢复待确认信息、四类办公平台二维码及回调确认、错误 DE 密码、绑定冲突、取消、停用绑定显示、原型解绑弹框的账号信息、取消与确认、最后一种方式拒绝且仅弹框提示、本地登录范围保存、过期及原 SSO 路径返回。回调补充覆盖登录路由、CAS/OIDC 回调路径无独立登录时沿用发起路径的最新 Token、原会话丢失及接口失败，核对登录页遮罩在等待认证结果时覆盖表单、失败后结束加载、原用户保持不变和冲突禁止确认。缺少有效绑定凭据的回调必须拒绝，普通登录仍走原守卫。绑定回归还模拟会话已过 90 秒但绑定未过期的情况，覆盖扫码页请求、回调语言初始化和确认阶段正常刷新 Token、同一浏览器其他标签页共享登录 Token 刷新，以及临时凭证有效期不延长、取消、完成和过期。临时凭证关联用户及本次浏览器流程，不关联具体登录 Token 字符串。不会访问真实身份源或业务库。

CLI 可先手动启动 `node tests/browser/fixtures/account-binding/server.mjs`，然后使用独立的 `-s=tapd-1022958` 会话访问本机夹具；API 合成响应由 Playwright 路由提供。复用手动启动的夹具运行 Test 时设置 `BINDING_SERVER=1`。关闭时只结束本任务的会话。

## Excel 追加预览与字段匹配滚动

```sh
npm --prefix tests/browser test -- --config=playwright.excel-append.config.mjs
```

独立夹具监听 `127.0.0.1:4201`，`tapd-1081874.spec.mjs` 另在真实抽屉中验证错误气泡的编译样式与尺寸，不触发校验接口。
远程 Excel 编辑页复用的 `SheetTabs.vue` 提示气泡由下列真实组件夹具回归（需已安装的 Chrome 或 `PLAYWRIGHT_CHANNEL`）：

```sh
npm --prefix tests/browser test -- --config=playwright.sheet-tabs-bubbles.config.mjs
```

夹具监听 `127.0.0.1:4204`，用合成错误验证单条与宽抽屉、30 条与内容区滚动、窄屏不超出视口，不连接产品后端。加载实际 `ExcelAppend.vue`、`FieldMappingTable.vue` 及表格下拉组件，使用合成的预览响应，不连接应用后端或写入数据。覆盖空预览、17 列宽表、高度较短或宽度很窄的抽屉，以及确实超宽的字段匹配表；验证空预览不绘制表格、真实滚动区域、表头固定、边界字段及映射选项可达。另覆盖 8 个与 100 个 Sheet 页签及抽屉缩窄场景，验证页签仅在溢出时显示左右滚动按钮、全部页签可访问和切换、选中项保持在可视区，且抽屉主体不产生横向溢出；窄屏和桌面视口下都检查实际 SVG 图标与左右按钮等大、居中，且两图标未被变形。校验通过后检查确认弹窗底部“取消”和“确认追加”的实际边界间距为 10px、垂直对齐且保持右侧布局，再检查追加请求内容与关闭状态，并验证抽屉只清除了默认内边距，正文底部保留操作栏避让：1920×972 无正文纵向溢出，较短的窗口允许按需滚动且内容不被遮挡。不是已登录产品页面或已上传 Excel 文件的回归。

## 远程 Excel 编辑页未保存提示回归

```sh
npm --prefix tests/browser test -- --config=playwright.datasource-exit.config.mjs
```

独立夹具监听 `127.0.0.1:4205`，直接加载真实的数据源抽屉、包装表单与 `ExcelRemoteDetail.vue`，仅替换网络响应、国际化、缓存与无关表单组件，使用合成远程 Excel 数据源，不连接产品后端、不保存数据。覆盖：未修改直接取消不弹未保存确认；仅点击「加载数据」读回服务端既有追加规则也不算用户修改；修改数据源名称后仍提示并支持取消/确认；放弃修改退出后再次打开未修改的数据源不沿用上次脏标记。不是已登录产品页面或真实构建的整站回归，不代表本地 Excel、其他数据源类型或保存链路已验证。
