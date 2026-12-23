# SQL Server N 字面量掩码回归

对应 `SqlUtils.maskSqlServerNvarchar` 把普通字符串中的 `N'` 误判为 SQL Server N 字面量，导致 `SELECT 'JOHN''S' AS name FROM customers` 等原本合法的 SQL 被改坏、Calcite 解析失败的问题。修复前函数只按“N/n 后跟单引号”逐字符替换；修复后按 SQL 词法边界识别独立 `N'...'` 字面量，普通字符串、转义单引号、注释和标识符内容原样保留。

## 运行

```sh
core/core-backend/src/test/scripts/sql-utils-nvarchar-mask/run-sql-utils-nvarchar-mask.sh
```

脚本会先安装 SDK、编译 core-backend，然后使用项目的 Calcite-DE 依赖编译并运行回归夹具，覆盖：

- 普通字符串 `'JOHN''S'`、`'JOHN'`、`'Alice'` 不被掩码且可解析；
- 行注释、块注释中的 `N'中文'` 不被掩码；
- 反引号/方括号标识符中的 `N'` 不被掩码；
- 独立 `N'中文'`、`n'abc'`、`N'JOHN''S'`、多字面量被掩码并在渲染后恢复为普通字符串字面量（去掉 N/n 前缀，避免 Calcite 执行阶段对非 ASCII N 字面量做 ISO-8859-1 编码失败）；
- 占位符与用户原始字符串冲突时自动加长，不误还原普通字符串；
- 未闭合的 `N'...` 不掩码，保留原始语法错误。

## 边界与未覆盖

- 使用项目实际 Calcite-DE 依赖做解析验证，不启动完整 DataEase 应用。
- 不连接真实 SQL Server 或其他业务数据源；正式验收需在隔离跨源数据集的自定义 SQL 预览/保存中执行普通字符串与中文 N 字面量查询，核对字段真实值。
