# MySQL 组的物理字段、联表与分页

五个直连产品各自使用表中的检索 ID。SQL 编辑器负责完整查询，计算字段抽屉可检索同篇后，使用数据集已有字段绑定公式。下表覆盖 20 个产品与专题 ID 组合。资料基线及逐项官方来源分别见 [MySQL 8.0.46](mysql-8.0.46.md)、[MariaDB 13.0.2](mariadb-13.0.2.md)、[TiDB 自建 8.5.8](tidb-8.5.8.md)、[StarRocks 3.5](starrocks-3.5.md) 和 [mongosqld 2.2 支持清单](mongo-guide.md)。

| 产品 | 专题 ID | 整篇结论与依据 |
| --- | --- | --- |
| MySQL | `identifiers` | 共享选用。分段反引号、名称内反引号转义、输入列与输出别名作用域、ANSI_QUOTES 以及字段绑定规则与 MariaDB 相同。 |
| MySQL | `pagination` | 独立修订。保留 8.0 窗口先算累计再取第二页的顺序、游标和 NULL 排序规则，未知版本直接按唯一键使用 LIMIT。 |
| MySQL | `query-blocks` | 独立保留。外连接 ON 谓词、ROLLUP、LATERAL 8.0.14 门槛及优化器提示均按 MySQL 查询块说明。 |
| MySQL | `sets-subqueries` | 独立保留。INTERSECT/EXCEPT 含 ALL 从 8.0.31 起可用，递归 CTE 的种子类型和深度条件须一起保留。 |
| MariaDB | `identifiers` | 共享选用。与 MySQL 共用反引号示例，派生表保留带空格的列名和保留字。会话模式未知时仍使用反引号。 |
| MariaDB | `pagination` | 独立修订。两种 LIMIT 写法的偏移量位置相反。10.6 起有 OFFSET/FETCH；WITH TIES 依赖 ORDER BY，按并列业务键排序可能超出页长。 |
| MariaDB | `ref-data-manipulation` | 独立修订。24 个官方 HELP 条目保留原小节名。交并差集、多重集行数、派生表分层聚合、标量子查询与 ALL/ANY 空集结果分别说明。 |
| TiDB | `identifiers` | 独立修订检索条件。正文除分段反引号，还包含 TiDB 会话变量、预处理值参数、计算字段绑定和跨源切换。 |
| TiDB | `joins-sets-cte` | 独立保留。8.5 自建的 LATERAL、JOIN ON 子查询执行限制及 INTERSECT/EXCEPT 不支持 ALL，与 MySQL 查询示例有差异。 |
| TiDB | `select-pages` | 独立修订。四行示例按唯一订单号取第二页；保留 TiDB 的 Region 抽样、FETCH、优化器提示和预览外层可能重排的说明。 |
| StarRocks | `grammar-select` | 独立修订检索和正则锚点说明。SEMI/ANTI、FULL OUTER、GROUPING SETS、PIVOT 与集合子句属于 3.5 的 SELECT 参考。 |
| StarRocks | `grouping-and-joins` | 独立保留。每客户预汇总、左联接保留行，以及 ROLLUP/CUBE/GROUPING SETS 均按 3.5 说明。 |
| StarRocks | `identifiers` | 独立修订。Catalog、库、表逐段引用，外表类型和列名以 Catalog 映射为准。 |
| StarRocks | `pagination` | 独立修订。唯一订单号适用于订单明细。聚合表以结果分组键定位一行，保留窗口分区和聚合状态条件。 |
| StarRocks | `ref-table-functions` | 独立修订。GENERATE_SERIES 输出一列多行，常量调用的 TABLE 包装、参数类型、NULL、方向及命名参数版本条件均按产品手册。 |
| MongoDB BI | `grouping-and-joins` | 独立修订。mongosqld 关系映射决定聚合粒度，连接展开的数组明细可能重复订单金额。 |
| MongoDB BI | `identifiers` | 独立修订。元数据中的一个列名可自带点，数据库或表限定符另行逐段引用，连接键取自映射。 |
| MongoDB BI | `pagination` | 独立修订。对映射关系使用 LIMIT/OFFSET。订单页需每订单一行，明细页需能唯一定位明细的组合键。 |
| MongoDB BI | `ref-join-expressions` | 独立修订。按 2.2 清单区分 INNER/LEFT/RIGHT、NATURAL 与 USING 的列要求、NULL 补行及结果重复。 |
| MongoDB BI | `ref-subquery-constructors` | 独立修订。ROW() 是按位置比较的行值构造器，其他子查询形式需要单独的连接器支持依据。 |

共享的 `identifiers` 只引用名称，输入列的数据类型、NULL 值和行数都保持原样，无外部 SQL 模板、额外组件或版本探测。两库在默认会话及 ANSI_QUOTES 条件下均可使用反引号；有关名称的大小写均依连接元数据。SQL 示例在 MySQL 8.0.46 和 MariaDB 13.0.2 返回一行 `(3,12)`，含反引号的列名经双写后返回 5。[共享正文](../../../core/core-backend/src/main/resources/ai/prompts/dialects/shared/identifiers.md) · [MySQL 标识符](https://dev.mysql.com/doc/refman/8.0/en/identifiers.html) · [MariaDB 标识符](https://mariadb.com/docs/server/reference/sql-structure/sql-language-structure/identifier-names)

四行订单按唯一号升序，每页两行时，第二页为 3、4。MySQL 8.0.46、MariaDB 13.0.2 已复核；TiDB 8.5.3 和 StarRocks 3.5.21 已有相同排序键及分页结果的 Provider 记录。MongoDB BI 的 2.2 是资料清单，已有 2.14.28 的运行记录未覆盖按数组明细分页。MongoDB BI 映射样本与 StarRocks 表函数边界仍需在相应实例补验。[TiDB 已有验证](tidb-8.5.8.md) · [StarRocks 已有验证](starrocks-3.5.md) · [MongoDB BI 已有验证](mongo-guide.md)

MariaDB 的默认模式和 Oracle 模式有不同的集合运算优先级；含末位并列的分页使用 ORDER BY。StarRocks 的整数表函数区分字面量 NULL 和取值为 NULL 的表达式。版本或映射未知时，按各自专题的前提选择兼容写法。[MariaDB EXCEPT](https://mariadb.com/kb/en/except/) · [MariaDB OFFSET/FETCH](https://mariadb.com/kb/en/select-offset-fetch/) · [StarRocks 3.5 GENERATE_SERIES](https://github.com/StarRocks/starrocks/blob/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference/sql-functions/table-functions/generate_series.md)
