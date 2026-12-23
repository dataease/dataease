# TiDB 8.5.8 自建集群只读方言对照

DataEase 单源直连的类型为 `TiDB`，专题 ID 位于 `tidb` 目录。跨源画布采用 Calcite。这里选择 TiDB Self-Managed 8.5 LTS 的 v8.5.8 作为文档和实现的比对点。已有连接的部署版本可用 `SELECT VERSION(), TIDB_VERSION()` 确认。核对日期为 2026-12-01。[专题文件](../../../core/core-backend/src/main/resources/ai/prompts/dialects/tidb/topics) · [PingCAP 8.5 手册固定版本](https://github.com/pingcap/docs/tree/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9) · [TiDB v8.5.8 源码](https://github.com/pingcap/tidb/tree/v8.5.8)

[逐项索引](tidb-8.5.8.tsv) 将每个名称或产生式关联到专题 ID 及官方固定版本行号。一个函数的手册、注册、聚合 AST 和语法证据可以各占一行。TiDB 手册明确采用 MySQL 兼容写法的数值、日期及字符串函数沿用项目已有示例，差异依据 TiDB 手册或实现调整。

| 索引项 | 行数 | 反查依据 |
| --- | ---: | --- |
| scalar-registry | 308 | v8.5.8 的 funcs 注册表逐项枚举，用解析器的名字常量还原公开拼写。第三列为内部最小/最大参数数，n 表示可变上限。解析器有时会追加隐式参数，如 CHAR 的字符集；用户 SQL 签名见同名手册行或专题。 [标量表](https://github.com/pingcap/tidb/blob/v8.5.8/pkg/expression/builtin.go#L646) · [名字常量](https://github.com/pingcap/tidb/blob/v8.5.8/pkg/parser/ast/functions.go#L35) |
| aggregate/window | 29 | 聚合和窗口 AST 名称常量，包括内部 firstrow。STD、STDDEV、VARIANCE 等公开别名同时按厂商手册登记。 [聚合 AST](https://github.com/pingcap/tidb/blob/v8.5.8/pkg/parser/ast/functions.go#L761) · [窗口 AST](https://github.com/pingcap/tidb/blob/v8.5.8/pkg/parser/ast/functions.go#L885) |
| manual | 442 | 按函数与运算符各章、JSON 子章、向量参考的名称表和函数标题列举，保留不同章节与别名。包含不支持、条件不一致、会改变状态的名称。 [函数目录](https://github.com/pingcap/docs/tree/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/functions-and-operators) · [向量函数](https://github.com/pingcap/docs/blob/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/ai/reference/vector-search-functions-and-operators.md) |
| grammar | 449 | SELECT、表与索引引用、CTE/集合、窗口、行值、字面量、数据类型及参数变体的源码产生式。第三列保留解析器记号，执行限制在对应专题。 [语法文件](https://github.com/pingcap/tidb/blob/v8.5.8/pkg/parser/parser.y) |
| query-hint | 47 | 优化提示的 44 个命名标题与 3 个旧别名。MPP、TiFlash、版本及权限条件见 query-hints。 [优化提示](https://github.com/pingcap/docs/blob/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/optimizer-hints.md) |
| type/literal、syntax、example、cloud-only | 46 | 38 个类型/字面量入口，6 个标识符、快照、分组或集合入口，1 个跨年样例和 1 个 Cloud 条件项。 [数据类型](https://github.com/pingcap/docs/blob/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/data-type-overview.md) · [查询语法](https://github.com/pingcap/docs/blob/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/sql-statements/sql-statement-select.md) |

## 升级与兼容差异

升级时先对比上述固定来源。分别检查新增名称、同名函数参数个数和 MySQL 兼容性段落。按新增语义更新正文、目录读取条件和索引行。查询权限、TiKV/TiFlash 下推及优化器的物理计划分别核实；引擎内可用的表达式可能留在 TiDB 层执行。

- 注册表包括将公开运算符或语法转换为内部函数的条目，记作 lowering。unavailable、outside、internal、parser 分别表示当前不可执行、超出业务只读范围、内部形式以及仅有解析器依据。CHECK/DML/DDL、文件输出、序列变更、锁操作与外部组件由 read-only-boundary 等专题解释。TiDB Cloud 独有部署不能直接扩大自建基线。[兼容性章节](https://github.com/pingcap/docs/blob/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/mysql-compatibility.md)
- 手册将 CHARSET、COERCIBILITY、COLLATION 列为不支持，v8.5.8 源码中三者均有求值实现。索引记为 version-check。手册将 JSON_APPEND 列为别名，标量表和解析器对 JSON_ARRAY_APPEND 的支持更明确，正文选用该拼写。[信息函数](https://github.com/pingcap/docs/blob/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/functions-and-operators/information-functions.md#L318) · [信息函数实现](https://github.com/pingcap/tidb/blob/v8.5.8/pkg/expression/builtin_info.go#L760) · [JSON 修改](https://github.com/pingcap/docs/blob/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/functions-and-operators/json-functions/json-functions-modify.md#L10)
- SQL 解析可接受 IGNORE NULLS、FROM LAST、GROUPS、窗口 DISTINCT，计划检查会拒绝。TiDB 正则采用 RE2，按位运算对二进制输入、STR_TO_DATE 的周/星期解析、JSON_STORAGE_FREE 和 EXCEPT/INTERSECT 的 ALL 形式都与其他 MySQL 系列资料有差异。各专题给出可用的替代写法和条件。[窗口计划检查](https://github.com/pingcap/tidb/blob/v8.5.8/pkg/planner/core/logical_plan_builder.go#L7287) · [字符串函数](https://github.com/pingcap/docs/blob/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/functions-and-operators/string-functions.md#L2343) · [集合运算](https://github.com/pingcap/docs/blob/64a9c4870ccaaeb7a26c859ffce1654c7b4261e9/functions-and-operators/set-operators.md)

## 定向验收

本地 Java 21 检查通过正式方言选择器及 `list_dialect_topics`、`read_dialect_guide` 检索并读取全部 24 篇专题。376 对函数、别名或提示与目标专题的映射命中，业务词“相似度”“历史快照”“累计额”“三值逻辑”在目录首页命中对应专题。单源返回 TiDB 的向量参考，跨源读取同一 ID 得到 UNKNOWN_TOPIC。自然年月模板与日期正文的展开一致。

资料和源码基线为 v8.5.8。实库验证使用官方 TiDB v8.5.3、单机 unistore 和只读测试账号。原生查询与 DataEase 正式 JDBC Provider 的 SQL 预览都返回 2024-01 金额 10、2025-01 金额 25、2025-11 金额 7。按唯一订单号分页，第二页的订单 3、4 对应累计额 35、42。计算字段助手对 ABS 提案通过预览，四行结果为 10、20、5、7；手动预览 MONTH 返回 1、1、1、11，助手静态公式规则拒绝直接提议 MONTH。

SQL 预览会在用户 SQL 外增加取样行数限制。本例在外层没有 ORDER BY 时实际返回了不同顺序的三个月桶，比较汇总时按年月键核对。v8.5.3 还执行了 vector-distance 专题中的两个向量示例：维数 2、L2 距离 3、L1 距离 3、负内积 -16、L2 范数 5；正交向量的余弦距离为 1。单机 unistore 未覆盖 TiFlash 索引计划。

| 入口 | 只读样本与核对结果 |
| --- | --- |
| 数据集 SQL | joins-sets-cte 的递归 1..3 后 EXCEPT 2，排序后应为 1、3。windows 的三笔金额 10、10、25 累计应为 10、20、45，并列名次 1、1、3。 |
| TiDB 扩展 | vector-distance 中 [3,4] 与 [0,4] 的 L2、L1、负内积应为 3、3、-16。旧版、缺 TiFlash 副本或向量索引的环境分别核对算值与计划。 |
| 计算字段 | 将已授权日期字段绑定到手动计算字段的月份提取公式，2024-01-10 和 2025-01-20 的逐行月份均为 1。SQL 的 DATE_FORMAT 自然年月键应分别为 '2024-01' 和 '2025-01'。聚合窗口和分页留在 SQL 编辑器。 |
