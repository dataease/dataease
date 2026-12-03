# MySQL 组的分组、排名与逐笔累计

在 SQL 编辑器和计算字段抽屉中，用下列业务词或函数名检索，再按产品栏的 ID 读取。13 个 ID 均保留为产品专稿，无模板依赖。各产品在聚合形式、窗口帧、去重类型或版本条件上存在整篇复用会影响结果的差异。

| 产品 | 专题 ID | 检索词 | 修订与独立依据 |
| --- | --- | --- | --- |
| MySQL | `aggregate` | 每组一行、去重人数、GROUP_CONCAT | 补业务检索和聚合预览说明。精确数 SUM 返回 DECIMAL，普通 JSON_ARRAYAGG 的顺序未定义，JSON 窗口和 ST_Collect 各有 8.0 小版本门槛。 |
| MySQL | `window` | 并列排名、逐笔累计、RANK | 补逐笔累计检索。保留默认 RANGE、显式 ROWS、8.0.22 起偏移参数的限制及原生 OVER 的编辑器边界。 |
| MariaDB | `ref-functions-and-modifiers-for-use-with-group-by` | 每组一行、去重人数 | 修正用 COUNT(*) 演示去重的示例，区分 NULL 与去重组合。GROUP_CONCAT 可在函数内 ORDER BY、LIMIT。 |
| MariaDB | `ref-window-functions` | 并列排名、逐笔累计 | 补可执行的名次与累计示例；保留 MEDIAN 及 WITHIN GROUP 的连续、离散分位数，LAG 使用两个参数。 |
| TiDB | `aggregate` | 每组一行、去重人数、APPROX_PERCENTILE | 补检索及公式边界。APPROX_COUNT_DISTINCT 估算基数；APPROX_PERCENTILE 的百分位参数是 1 至 100 的整数常量。 |
| TiDB | `windows` | 并列排名、逐笔累计、RANK | 补业务检索。保留 tidb_enable_window_function 条件和 TiDB 对窗口 DISTINCT、FROM LAST 等的计划检查。 |
| StarRocks | `analytic-results` | 逐笔累计、并列排名 | 修订保留明细的示例，区分参与排名的金额和用于稳定累计的唯一键。与 MongoDB BI 的同名专题执行能力不同。 |
| StarRocks | `analytics` | 精确去重、BITMAP_UNION_COUNT | 补位图元素基数、整数一一映射和哈希碰撞的区别。HLL 状态另走近似基数聚合。 |
| StarRocks | `grammar-window` | 并列排名、QUALIFY | 补 3.5.21 的能力边界与可执行的分组数组示例。QUALIFY 可筛选并列名次；本版本拒绝窗口 ARRAY_AGG 和 AVG(DISTINCT)。 |
| StarRocks | `ref-aggregate-functions-1` | 每组一行、近似去重、HLL_UNION_AGG | 修正 COUNT 的三种口径、GROUPING 的小计标志及 HLL_UNION_AGG 的返回值。BITMAP、HLL 状态和估算基数使用不同函数。 |
| StarRocks | `ref-aggregate-functions-2` | 加权分位数、去重人数、DS_THETA_COUNT_DISTINCT | 修正加权近似分位数的可执行拼写；保留 DataSketches HLL/Theta、权重类型、精确分位数入口和漏斗聚合。 |
| MongoDB Connector for BI | `analytic-results` | 每组一行、并列排名 | 改用实测分组和有唯一键的明细排序。mongosqld 2.14.28 不接受 RANK() OVER；有序明细可交给具备窗口能力的后续环节累计或排名。 |
| MongoDB Connector for BI | `ref-group-by-aggregate-functions` | 去重人数、COUNT | 修正从 MySQL 带入的可选 OVER 和多表达式 COUNT(DISTINCT)；保留实测的单表达式去重及普通聚合 DISTINCT。 |

## 并列与 NULL 对照

订单号和金额取 (1,10)、(2,10)、(3,25)。按金额分组后，金额 10 有两笔、合计 20；金额 25 有一笔、合计 25。MySQL 8.0.46、MariaDB 13.0.2、TiDB 8.5.3 和 StarRocks 3.5.21 均核对了以下逐行结果。外层按 id 输出；排名按金额；逐笔累计按金额、id 排序。

| id | RANK | DENSE_RANK | SUM 显式 ROWS 至当前行 | SUM 只按金额排序、采用默认帧 |
| --- | --- | --- | --- | --- |
| 1 | 1 | 1 | 10 | 20 |
| 2 | 1 | 1 | 20 | 20 |
| 3 | 3 | 2 | 45 | 45 |

金额再加一个有类型的 NULL 后，COUNT(*)、COUNT(amt)、COUNT(DISTINCT amt) 在上述四库和 mongosqld 2.14.28 分别为 4、3、2。MongoDB BI 的 UNION ALL 样本将末支写成 `SELECT CAST(NULL AS SIGNED) AS amt`，未标类型的 NULL 分支在该预览失败。该连接器按金额倒序、订单号升序输出的订单为 3、1、2。SQL 协议报告 5.7.12，连接器身份来自 mongosqld 的产品标识。[连接器支持清单和版本辨别](mongo-guide.md)

## 产品特有结果与来源

- MySQL 与 TiDB 的窗口排序样例相同，但全文各自限定小版本、配置、允许的参数及窗口能力。TiDB 手册和源码按 8.5.8 核对，执行样本为 8.5.3。[MySQL 8.0 窗口帧](https://dev.mysql.com/doc/refman/8.0/en/window-functions-frames.html) · [MySQL 8.0.46 资料](mysql-8.0.46.md) · [TiDB 8.5.8 资料及 8.5.3 环境](tidb-8.5.8.md)
- MariaDB 13.0.2 的 GROUP_CONCAT 对 10、10、25、NULL 按金额降序限制两项得到 25/10。10 与 20 的中位数及连续 0.5 分位数为 15，离散 0.5 分位数为 10。先前真实模型按日期、编号累计的自然提问主动检索并读取了本库窗口专题，对照负额筛选题返回零行。[MariaDB 资料及真实编辑器验收](mariadb-13.0.2.md) · [MariaDB 窗口帧和排名](https://mariadb.com/docs/server/reference/sql-functions/special-functions/window-functions/window-functions-overview)
- StarRocks 3.5.21 对 10、10、25 同时给出精确位图基数 2 和 HLL 估计值 2。单个样本相等不保证后者精确。ROLLUP 的真实 NULL 返回 GROUPING=0，总计的 NULL 返回 1。10 与 20 的连续 0.5 分位数为 15，离散 0.5 分位数为 20。[COUNT](https://github.com/StarRocks/starrocks/blob/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference/sql-functions/aggregate-functions/count.md) · [HLL_UNION_AGG](https://github.com/StarRocks/starrocks/blob/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference/sql-functions/aggregate-functions/hll_union_agg.md)
- StarRocks 的固定 3.5 分支手册列出窗口 ARRAY_AGG；3.5.21 实例拒绝 OVER ()、仅 ORDER BY 及显式 ROWS 三种形式。普通 `ARRAY_AGG(amount ORDER BY order_id)` 分组成功。加权分位数源页的签名使用 WEIGHT，实库拒绝该名；采用源页示例的 WEIGHTED 拼写，3 和 4 参数均可执行。权重 1 的 10、10、25 样本在 p=0.5 时两种调用都返回 10。[窗口参考](https://github.com/StarRocks/starrocks/blob/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference/sql-functions/Window_function.md) · [加权分位数签名与示例](https://github.com/StarRocks/starrocks/blob/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference/sql-functions/aggregate-functions/percentile_approx_weight.md)
- MongoDB BI 2.14.28 对 10、10、20 的 SUM、AVG、MIN、MAX 加 DISTINCT 分别返回 30、15、10、20。多列 COUNT(DISTINCT a,b) 被拒绝；先筛除含 NULL 的组合并按 a、b 分组，外层 COUNT(*) 对 (10,1)、(10,1)、(10,2)、(20,NULL) 返回 2。执行能力按连接器确认，BSON 到 SQL 列的映射取决于部署的 schema。[MongoDB BI 官方支持清单](https://www.mongodb.com/docs/bi-connector/current/supported-operations/) · [本库逐项来源](mongo.tsv)

两种正式助手在五个直连产品的已知版本及未知版本均能检索并读回各自完整正文。计算字段抽屉可以绑定单参数 SUM，原生 RANK 和带 OVER 的 SUM 提案会被校验拒绝。数据集明细里的聚合预览占位表示应按图表实际分组核对聚合值。
