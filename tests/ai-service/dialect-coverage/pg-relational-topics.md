# PostgreSQL、KingbaseES、GaussDB 的名称、行来源与分页

按作者要解决的问题对照 20 个产品专题。三库的名称引用 ID 都是 `identifiers`，但 PostgreSQL 规定未引用名称折叠为小写并使用搜索路径，KingbaseES 需要检查兼容模式与大小写配置，GaussDB 还区分标识符与列值的字符序。三篇共用双引号引用规则，分别说明各库的名称解析条件。分组取首行在 PostgreSQL、KingbaseES 的分页专题和 GaussDB 的 SELECT 子句专题中。各产品保留自己的专题入口，复用适用的查询示例。

## PostgreSQL 17.12

| 专题 ID | 核对结论及定位依据 |
| --- | --- |
| `identifiers` | 补“物理字段”检索。逐段引用模式、表和列，名称内的双引号写两次，使用表别名后按别名限定。[词法](https://www.postgresql.org/docs/17/sql-syntax-lexical.html) |
| `joins` | 补“联表”检索和 14 起可为 USING 合并列取别名的条件。LEFT JOIN LATERAL 展开空数组时保留左行，WITH ORDINALITY 只给实际元素编号。[表表达式](https://www.postgresql.org/docs/17/queries-table-expressions.html) · [14 版本说明](https://www.postgresql.org/docs/release/14.0/) |
| `paging` | 补第二页和每组首行的检索，区分总排序的固定页长、DISTINCT ON 的组内顺序和 13 起 FETCH WITH TIES 的并列边界。版本未知时可用 RANK 子查询保留边界。[SELECT](https://www.postgresql.org/docs/17/sql-select.html) · [13 版本说明](https://www.postgresql.org/docs/release/13.0/) |
| `set-cte` | 补“集合运算”检索。保留重复行计数、空集、递归终止与 PG 的运算优先级。CTE 物化选项始于 12，SEARCH / CYCLE 始于 14。[集合运算](https://www.postgresql.org/docs/17/queries-union.html) · [12 版本说明](https://www.postgresql.org/docs/release/12.0/) · [14 版本说明](https://www.postgresql.org/docs/release/14.0/) |
| `ref-subquery` | 保留。ANY / SOME、ALL、IN 等比较适用于单值和行构造器。NOT IN 遇右侧 NULL 且无匹配时得到未知，ALL 遇空集为真。[子查询比较](https://www.postgresql.org/docs/17/functions-subquery.html) |
| `ref-srf` | 明确 generate_series 的 NULL、零步长与 16 起的第四个时区参数。还收录 generate_subscripts 的真实数组下标和反序重载。[集合返回函数](https://www.postgresql.org/docs/17/functions-srf.html) · [16 版本说明](https://www.postgresql.org/docs/release/16.0/) |
| `ext-tablefunc` | 保留。需要目标库启用 tablefunc；crosstab 的输出记录由调用方声明，connectby 的可选排序和路径参数影响结果列。与内建 PIVOT 的整篇签名和结果不同。[tablefunc](https://www.postgresql.org/docs/17/tablefunc.html) |
| `ext-tsm-system-rows` | 保留。启用对应扩展后按目标行数进行块抽样，表足够大时 SYSTEM_ROWS(3) 返回三行。与按比例或运行时间取样的条件不同。[tsm_system_rows](https://www.postgresql.org/docs/17/tsm-system-rows.html) |
| `ext-tsm-system-time` | 保留。启用对应扩展后 SYSTEM_TIME 的参数是毫秒数，行数随读取速度变化。[tsm_system_time](https://www.postgresql.org/docs/17/tsm-system-time.html) |

## KingbaseES V8

| 专题 ID | 核对结论及定位依据 |
| --- | --- |
| `identifiers` | 补“物理字段”检索，按元数据逐段引用名称。未引用名称的解析取决于实例兼容设置。[KingbaseES 资料基线](kingbase-guide.md) |
| `grouping-and-joins` | 补“联表”检索。PG 兼容模式的集合运算按可合并类型组合结果，LEFT JOIN 后用 WHERE 要求右侧非空会丢掉未匹配行。[查询与子查询](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/SQL_Queries_and_Subqueries.html) |
| `pagination` | 补 DISTINCT ON 的组内顺序、FETCH ONLY 和保留前 N 行并列的 RANK 筛选。ROWNUM 在取行时赋值，需单独核对目标模式。[V8 SELECT](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/SQL_Statements_10.html) · [ROWNUM](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/pseudocolumns.html) |
| `grammar-query` | 所有模式优先用条件聚合和 UNION ALL。V8 专用 PIVOT 隐式分组，UNPIVOT 默认排除空值，V009R001C010 PG 模式实测拒绝两者。还收录 DUAL、层次递归、查询排序和 MySQL 模式的列别名。[查询与行列转换](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/SQL_Queries_and_Subqueries.html#pivot) |

## GaussDB 集中式 V2.0-8.x

| 专题 ID | 核对结论及定位依据 |
| --- | --- |
| `identifiers` | 保留。“物理字段”已命中。双引号逐段引用物理名，值的字符序另受模式、表、列等配置影响。[关键字](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0330.html) · [列级字符序](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1673.html) |
| `select` | 补“联表”检索。左表的未匹配行影响 COUNT(*) 和 COUNT(右表键) 的结果；集合差可写 EXCEPT 或 MINUS。[连接查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1704.html) · [复合查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1707.html) |
| `pagination` | 补边界并列时的 RANK 和 ROWNUM 的下界限制。集中式手册列出的 FETCH 结尾是 ONLY。ROWNUM > 2 不能用于跳过前两行。[SELECT 综合语法](https://support.huaweicloud.com/intl/zh-cn/centralized-devg-v8-gaussdb/gaussdb-42-0681.html) · [ROWNUM](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0425.html) |
| `select-clauses` | 补“每组首行”检索。DISTINCT ON 的排序最左项匹配分组键，另加时间和唯一号确定组内首选。分组集合、CTE、窗口和采样各自保留集中式 SELECT 的适用条件。[SELECT 综合语法](https://support.huaweicloud.com/intl/zh-cn/centralized-devg-v8-gaussdb/gaussdb-42-0681.html) |
| `advanced` | 修订。树查询优先 WITH RECURSIVE，固定渠道的行列转换优先条件聚合和 UNION ALL。另说明兄弟排序、按名查询物理分区与专用行列转换的适用条件。[SELECT 综合语法](https://support.huaweicloud.com/intl/zh-cn/centralized-devg-v8-gaussdb/gaussdb-42-0681.html) |
| `hierarchy` | 保留。CONNECT_BY_ROOT 读取根节点值，SYS_CONNECT_BY_PATH 返回沿路拼接的文本，均依赖层次查询。[层次递归函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0406.html) |
| `series` | 修正三个 generate_series 重载的参数与结果。interval 步长按起止时间的类型保留时区，NULL 输入产生零行。另含按名称返回函数 OID 的产品专有函数。[序列号生成函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2048.html) |

## 行值与适用环境

| 场景 | 实际执行结果 |
| --- | --- |
| 四笔订单按唯一键取第二页 | PostgreSQL 17.12、KingbaseES V009R001C010 的 PG / SQL Server 模式、openGauss 5.0.0 A 模式，用双引号引用含空格的订单号，结果均为 3、4。 |
| 金额 40、30、30、10 的前两行含边界并列 | 上述四个环境用 RANK() 取到 40、30、30。PG 17.12 的 FETCH FIRST 2 ROWS WITH TIES 仅按金额排序得到三行，再加唯一号排序只得两行。 |
| 每位客户最新一单、同时间按订单号降序 | PG 17.12、KingbaseES V009R001C010 PG 模式、openGauss 5.0.0 A 模式的 DISTINCT ON 均取客户 1 的订单 2、客户 2 的订单 4。openGauss 先按订单号降序再用 ROWNUM 截前两条，得到 4、3。 |
| 行列转换 | KingbaseES V009R001C010 PG 模式以派生表或命名 CTE 为输入，V8 手册的 PIVOT、UNPIVOT 均报语法错误。条件聚合得到商店 A 的网店金额 12、门店金额 3。UNION ALL 对网店 8、门店 NULL 保留两行，外层排除 NULL 后只剩网店一行。 |
| 集合返回函数 | PG 17.12 和 openGauss 5.0.0 A 模式，09:00 到 10:00 以 30 分钟为步长返回三行。两个环境的带时区重载都返回 timestamp with time zone，NULL 起点与步长方向相反分别得到零行。PG 第四参指定 America/New_York，以一天步长跨越夏令时结束时，对应 UTC 时刻依次为 16:00、17:00、17:00。 |

正式 SQL 与计算字段场景均能按本库 ID 检索并读取专题。排序、分页、联表和表函数的 SQL 示范作用于整个查询，计算字段通过自身的公式清单绑定字段。PostgreSQL 的三个扩展示例沿用 17.12 扩展库验收。KingbaseES 资料版本为 V8，实测版本为 V9；商业 GaussDB 集中式 8.x 的实库结果仍待补录。[PG 17.12 实测范围](pg-17.12.md) · [KingbaseES 模式对照](kingbase-guide.md) · [GaussDB 资料与验证边界](gaussdb.md)

KingbaseES V009R001C010 的 PG、SQL Server 两种模式和 openGauss 5.0.0 A 模式均通过了相同的固定渠道样例。条件聚合得到 web 合计 12、store 合计 3。用 UNION ALL 拆列得到 web 为 8、store 为 SQL NULL，加外层空值筛选后只剩 web 一行。
