# 空白名称页面回归

从主仓库根目录执行：

```sh
PLAYWRIGHT_TEST_MODULE="$PWD/tests/browser/node_modules/@playwright/test" node tests/browser/node_modules/@playwright/test/cli.js test --config core/core-frontend/tests/blank-name/playwright.config.cjs
```

夹具仅监听 `127.0.0.1:7117`，加载真实组织、角色、用户管理和个人资料组件及校验工具，使用合成 API/Store 边界。新增/编辑均覆盖普通与 Unicode 空白、零宽/格式字符、盲文空白、韩文填充符及混合输入；拒绝空白名称提交，正常内部空格原样提交。不访问实际后端或业务数据库。

`cases.json` 同时供前端和 XPack 回归读取。`classifier.cjs` 加载真实 TypeScript 工具，在内存中转换后输出所有空白码点范围；XPack 的 `tests/blank-name/run.py` 对照 Java 实现逐码点验证。生产使用固定范围，规则调整需同步前后端；此次统一的是空白判定，长度、特殊字符和查重继续遵循既有规则。

本次验证：8 项页面回归、869 项后端入口断言、54 项 XLSX/批量导入断言及全部 1,114,112 个 Unicode 码点的一致性比对通过。独立 Playwright CLI 在前一轮已确认单空格组织名显示校验错误且未提交。

Prettier 和新增工具/测试的 ESLint 检查通过；强制检查用户管理表单时有原有空函数错误（`@typescript-eslint/no-empty-function`），本次未改动该处。
