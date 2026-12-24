# 自定义 SQL Schema 回归

通过 `SqlUtils.addSchemaChecked` 验证表名的 schema 限定、普通字符串和转义单引号、注释、带反引号的标识符，以及未闭合字面量的语法错误。

## 运行

```sh
bash core/core-backend/src/test/scripts/sql-utils-nvarchar-mask/run-sql-utils-nvarchar-mask.sh
```

脚本安装 SDK 并编译 standalone 后端，使用项目的 Calcite-DE 依赖运行回归夹具。验证范围为 SQL 解析和渲染。
