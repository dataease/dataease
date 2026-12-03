# KingbaseES V8 只读方言对照

KingbaseES 单源关系查询。核对日期为 2026-12-01，依据为[KingbaseES V8 SQL 手册的函数页](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html)及同一手册的查询、类型、条件、表达式与运算符章节。

[逐项来源表](kingbase.tsv) 包含 666 条映射记录，其中 24 条注明范围外。不同来源或重载可能映射至同一专题。正式宿主发布 28 篇专题。

按产品函数标题、兼容模式和语法章节核对，另拆出 REGR 家族。Oracle/MySQL 模式专用项保留模式标记，实际数据库的模式影响名称、空字符串、隐式类型与部分函数。文件、写入和运维操作列入范围外。

两个助手共享检索与正文读取。计算字段的草稿应用仍通过 DataEase 的字段引用和公式校验。原生 SQL 函数的存在不能单独授予计算字段执行能力。

## 兼容模式专题的归属

三篇均独立维护，按同一版本的模式划分适用条件。每篇说明宿主的 PostgreSQL 生成规则、模式未知时的处理和计算字段的公式限制。三篇均未引用年月模板。

| 专题 | 独立维护的依据 |
| --- | --- |
| `ref-mysql-1` | V8 MySQL 模式的 CONCAT 支持多个参数，任一为 NULL 即返回 NULL，含二进制输入时返回 varbinary。Oracle 模式的参数数量和 NULL 结果不同。[MySQL 模式 CONCAT](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#concat-mysql) |
| `ref-mysql-2` | V8 MySQL 模式的 WEEK 可以用第二个参数控制周编号，默认规则下 2022-01-02 返回 1。UNIX_TIMESTAMP 的各个重载按独立调用读取。两者的版本和模式条件属于 KingbaseES 专稿。[WEEK](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#week-mysql) · [UNIX_TIMESTAMP](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#unix-timestamp-mysql) |
| `ref-oracle` | V8 Oracle 模式的 CONCAT 接受两个文本参数，其中一个为 NULL 时返回另一个；同篇还收录该模式的 ADD_MONTHS、JSON 和日期表达式。[Oracle 模式 CONCAT](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#concat-oracle) · [ADD_MONTHS](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#add-months-oracle) |

上述函数的依据为 V8 手册。下方同一 V9 版本的 PG 与 SQL Server 模式实测用于核对宿主生成规则，V8 的 MySQL、Oracle 模式专用示例仍待对应实例复核。

## 相同数据库版本的两种兼容模式

DataEase 的 KingbaseES Provider 默认按 PostgreSQL（PG）方言生成 SQL。单源 SQL 助手与计算字段助手采用相同的默认写法。Provider 和助手均不会根据实例的 `database_mode` 自动改用另一种方言，其他模式的连接也可以使用两个编辑器。

2026-12-02，两个真实连接的 `version()` 均返回 KingbaseES V009R001C010，`current_setting('database_mode')` 分别返回 `pg` 和 `sqlserver`。两套实例均经 DataEase 的 SQL 预览和计算字段预览取数。

| 实测项 | PG 兼容模式 | SQL Server 兼容模式 |
| --- | --- | --- |
| 自然月汇总 | 真实模型在自然题中主动读取 `monthly`，显式参考题读取 `date`。两条建议均用 `TO_CHAR(d,'YYYY-MM')`，回放得到 2024-01 合计 17（10 + 7），2025-01 合计 25。 | 自然题、显式参考题和另行告知模式的题目均生成 `TO_CHAR(d,'YYYY-MM')`。三条建议在 DE 预览中均报函数不存在。 |
| 取月份数字 | `EXTRACT(MONTH FROM d)` 将三笔一月的金额合为 42。 | 该实例在 DATE 列上执行 `EXTRACT(MONTH FROM d)` 报错。 |
| 窗口累计与分页 | 按订单号累计后取第二页，得到订单 3、4 的累计额 35、42。 | 累计额依次为 10、20、35、42；按订单号分页得到 3、4。 |
| 常规筛选与计算字段 | 常规筛选直接生成 SQL，返回 25。计算字段助手生成 `ABS([金额])`，校验为 `DETAIL_PASS`，实测 -10、25 得 10、25。 | 同一筛选和绝对值公式均得到相同结果。 |

补充 PG 生成规则后，在加载新提示的宿主上开启两个真实模型会话。SQL 助手收到实例为 SQL Server 兼容模式的信息后，仍说明 DE 默认按 PostgreSQL 生成，并直接给出筛选草稿，实库返回 2025-01-02、25。PG 连接的计算字段助手也直接给出绝对值公式并说明同一生成规则，按字段绑定预览得到 10、25。

这些结果覆盖 V009R001C010 的两个实际模式。目录的原厂资料基线仍为 V8。
