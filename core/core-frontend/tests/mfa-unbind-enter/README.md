# 个人信息与 MFA 取消绑定弹窗回归

复用仓库 `tests/browser` 的 Playwright Test 和本机 Chrome。在该工具的依赖已安装后，从 `core/core-frontend` 执行：

```sh
NODE_PATH=../../tests/browser/node_modules ../../tests/browser/node_modules/.bin/playwright test --config tests/mfa-unbind-enter/playwright.config.cjs
```

夹具挂载真实个人信息页面、编辑抽屉、用户 API 封装和 Element Plus，替换 HTTP 请求层、Store、路由、国际化和无关子页面。全部响应均为合成数据，不连接真实后端或修改真实 MFA。临时服务仅监听 `127.0.0.1:7098`，测试后自动停止，失败截图写入系统临时目录。

个人信息用例校验展示、编辑和保存后刷新均按需查询本人角色名，不调用角色管理接口，保存时不回传角色。另覆盖默认无参请求、旧响应缺少角色名、管理员缺少状态、加载失败及重试。延迟编辑响应时，切换页签后旧请求不能再打开抽屉，也不能改变新请求的加载状态。长度为 64 个中文字符的角色名应在抽屉内换行。

覆盖空值、格式错误、六位验证码输入后按回车时 URL 不变、不发生页面导航、弹窗仍在且不发送取消绑定请求；确认按钮仍校验验证码并发送一次请求，取消后可重新打开。

修复前六位验证码回车用例复现 `/#/user-center/index?tab=1` 变为 `/?#/user-center/index?tab=1`。此验证不覆盖真实权限、TOTP、全局 MFA 策略和完整登录路由。
