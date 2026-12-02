# SQL Server 2022 只读查询方言对照

DataEase 内置类型 `sqlServer` 在单源直连时使用 SQL Server T-SQL。资料基线为 SQL Server 2022（16.x），数据库兼容级别 160。检索日期为 2026-12-01。Microsoft Learn 中目标版本参数为 `view=sql-server-ver16`。微软文档在原页中同时描述多个产品，已按 SQL Server 本地数据库引擎的适用范围区分 Fabric、Synapse、Azure 专属及 17.x 形式。[Microsoft Learn T-SQL](https://learn.microsoft.com/en-us/sql/t-sql/language-reference?view=sql-server-ver16)

[逐项对照](sqlserver-2022.tsv) 的 source 是固定快照下 `docs/{source}.md` 的路径。每条记录的版本和检索日期沿用上述基线。该快照包含 1156 个核对页面；有多个独立签名、类型、操作符或语法分支的页面可有多行。不同目录涵盖同一主题时保留各自的依据。微软原文中的函数说明和语法按查询专题重新组织，补充了中文解释、实参和预期样本。[MicrosoftDocs/sql-docs 固定快照](https://github.com/MicrosoftDocs/sql-docs/tree/4215e24edcef6fda4223a34c8f37aac4513d81cc/docs) · [Microsoft 文档许可 CC BY 4.0](https://github.com/MicrosoftDocs/sql-docs/blob/4215e24edcef6fda4223a34c8f37aac4513d81cc/LICENSE)

| 原厂目录 | 专题归属 | 范围外 |
| --- | ---: | ---: |
| `relational-databases/system-dynamic-management-objects` | 34 | 275 |
| `relational-databases/system-functions` | 73 | 4 |
| `t-sql/data-types` | 80 | 7 |
| `t-sql/functions` | 347 | 55 |
| `t-sql/language-elements` | 62 | 57 |
| `t-sql/queries` | 62 | 12 |
| `t-sql/spatial-geography` | 88 | 0 |
| `t-sql/spatial-geometry` | 95 | 0 |
| `t-sql/xml` | 12 | 5 |

`other-version-or-engine` 表示页面本身属于另一产品或更高版本。`dml`、`select-into`、`default-constraint`、`advances-sequence`、`batch-or-state` 和 `trigger` 分别依赖写入、建表、定义默认值、推进序列、批处理控制或触发器上下文。`procedural-type`、`legacy-text-handle`、`stream-handle`、`clr-serialization` 依赖表/游标变量、旧式文本指针、流式事务或 CLR 编程序列化。`credential-export` 和 `credential-admin` 涉及凭据管理。`system-view-or-index` 标示管理视图或其分类导航，单独的查询表值函数已经映射。系统对象、索引、组件或相应元数据权限必须由当前连接具备。

## 样本与实测边界

分页专题按服务端是否达到 2012（11.x）选择行号分页或 OFFSET/FETCH。当前数据库的兼容级别另用于选择函数专题，低于 130、130 至 159、160 及以上分别覆盖 JSON 行集与生成序列的能力差异。引擎版本和兼容级别各自未知时，其对应的专题使用通用正文。[Microsoft ORDER BY](https://learn.microsoft.com/en-us/sql/t-sql/queries/select-order-by-clause-transact-sql?view=sql-server-ver16) · [OPENJSON](https://learn.microsoft.com/en-us/sql/t-sql/functions/openjson-transact-sql?view=sql-server-ver16) · [GENERATE_SERIES](https://learn.microsoft.com/en-us/sql/t-sql/functions/generate-series-transact-sql?view=sql-server-ver16)

自然年月、累计后分页、关联子查询、条件表达式、窗口、JSON/XML 和空间距离专题提供可以直接用于只读 SELECT 的示例及预期。SQL Server 数据源在本地 DataEase 3 的连接校验返回 40001，未取得数据库版本或执行结果。上述目标版本和样本值依据文档，SQL 实库查询和计算字段数据库预览待有可用的 SQL Server 环境再核验。

宿主工具采用现有 Java 21 依赖运行。基线上解析 sqlServer 得不到本地方言。加入资源后，实际方言解析、专题目录与单篇读取工具可打开全部 42 篇正文。按「分页」「自然年月」「递归」「坐标」「几何形状」「最大」及 DATETRUNC、PERCENTILE_CONT、OPENJSON 检索均命中对应专题，月份模板解析为 `CONVERT(char(7), date_column, 126)`。该验证针对宿主工具，未连接真实模型或 SQL Server。
