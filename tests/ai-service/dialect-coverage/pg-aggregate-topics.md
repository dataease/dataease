# PostgreSQL、KingbaseES 与 GaussDB 的聚合、窗口和统计

金额为 10、10、25 时，只按金额排名才能保留并列。RANK 得 1、1、3，DENSE_RANK 得 1、1、2。只按金额排序，SUM 的默认窗口帧使前两行都累计到 20。按金额和唯一订单号排序，再指定 ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW，三行分别累计为 10、20、45。以上结果均在 PostgreSQL 17.12、KingbaseES V009R001C010 的 PG 和 SQL Server 模式，以及 openGauss 5.0.0 A 模式核对。两助手在 KingbaseES 和 GaussDB 直连都优先使用 PostgreSQL 写法。需要回退时先找等价的 PostgreSQL 写法，再按实际版本和已确认模式核对专用写法。

23 个产品与专题 ID 均独立维护。两个助手读取各自执行方言的同一套目录和正文。各篇没有月份模板依赖。相同的窗口、聚合和回归示例只占对应正文的一部分，下表列出整篇不能跨产品共用的具体边界。

## PostgreSQL 17.12

核对 PostgreSQL 17.12 的函数目录、聚合与窗口章节及 intagg 模块。较新重载按目标 PostgreSQL 版本核对。[逐项索引](pg-17.12.tsv) · [普通、统计与有序集合聚合](https://www.postgresql.org/docs/17/functions-aggregate.html) · [窗口函数](https://www.postgresql.org/docs/17/functions-window.html)

| 专题 ID | 结论及依据 |
| --- | --- |
| `ext-intagg` | 保留。旧版兼容扩展需在当前库启用 intagg 1.1，聚合接受 integer，展开返回多行。17.12 实测实例列为可用但未安装。[intagg](https://www.postgresql.org/docs/17/intagg.html) |
| `grouping` | 保留。聚合 FILTER、ROLLUP、CUBE、GROUP BY DISTINCT、GROUPING 位掩码和两种分位数同篇。最右键对应最低位。 |
| `ref-aggregate-1` | 修订按序数组聚合示例。任意非空代表值 ANY_VALUE 从 16 起提供，支持 MIN 的输入可按业务需要选最小值。BIT_XOR 从 14 起提供。[16 发布说明](https://www.postgresql.org/docs/16/release-16.html) · [14 发布说明](https://www.postgresql.org/docs/14/release-14.html) |
| `ref-aggregate-2` | 修订 GROUPING 排序。SQL/JSON 数组、对象聚合及 JSON/JSONB 的 strict、unique 系列从 16 起可用。旧版数组写法分别保留零行、全 NULL、混合输入的结果；对象另核对空键和重复键。[15 聚合函数](https://www.postgresql.org/docs/15/functions-aggregate.html) · [16 聚合函数](https://www.postgresql.org/docs/16/functions-aggregate.html) |
| `ref-aggregate-3` | 修订中位数检索。连续分位可插值，离散分位选实际输入，另含多分位数组、多范围合并及假设行排名。 |
| `ref-aggregate-4` | 修订数值线性预测与 NULL 边界。REGR 接受双精度数值对，REGR_COUNT 返回 bigint。还涵盖 SUM、STRING_AGG、样本和总体统计的多种类型。 |
| `ref-aggregate-5` | 修订样本方差检索。VAR_SAMP 和 VARIANCE 至少需要两个非空数值，XMLAGG 另按聚合顺序连接非空 XML。 |
| `ref-window` | 修订并列排名与计算字段适用位置。PG 的 LAG/LEAD 保留 NULL，默认参数在偏移越界时生效。其他两库的综合页另列不同的重载和兼容语法。 |
| `window-frames` | 修订逐行累计、同值默认帧与 SQL 入口。GROUPS、带偏移的 RANGE、EXCLUDE 及 LAST_VALUE 全分区帧均属本篇范围。 |

在 PostgreSQL 9.6.24 和 17.12 上，旧版替代写法遇到零行返回 SQL NULL，遇到一行 SQL NULL 返回空数组，输入 7、NULL、9 时返回 [7, 9]。同一输入在 17.12 的 json_agg_strict 和 jsonb_agg_strict 得到相同的数组。普通 json_agg 保留输入的 null。9.6.24 的系统目录没有 any_value、bit_xor 或 json_agg_strict，15、16 的版本界线按上表的发行说明与函数目录核对。

17.12 的其他合成样本中，10 和 20 的连续中位数为 15，离散中位数为 10。一个非空观测的样本标准差为 NULL。

## KingbaseES

资料基线为 V8 的聚合与窗口章节。两种 V9 实测模式均能直接执行上文的 PostgreSQL 窗口、REGR、单组两种分位数和按序 STRING_AGG。版本和模式决定其他签名的可用性。[V8 函数手册](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html) · [逐项索引](kingbase.tsv)

| 专题 ID | 结论及依据 |
| --- | --- |
| `analytic-results` | 修订。按金额排名保留并列、按唯一键累计、精确去重时排除 NULL。三种需求同篇，与 PG 的帧规格页范围不同。 |
| `ref-analytic` | 修订。纠正原 LAG 缺少 OVER 和 LISTAGG 示例的排序拼写，区分假设行排名和逐行窗口。PG 优先的按序 STRING_AGG、分组内连续/离散分位，与 V8 额外列出的分析调用、ARRAY_AGG 和方差同篇。[LAG](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#lag) · [LISTAGG](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#listagg) |
| `ref-builtins-2` | 修订相关系数和计数口径。保留 CORR、COVAR、CUME_DIST、COUNT、GROUPING 与编码、数学、日期、XML、会话函数的逐项映射。回归参数转到 regression-and-mid。 |
| `regression-and-mid` | 修订成对非空样本、斜率无定义和线性估计。MID 的 MySQL 模式条目仍归此篇，按字符截取默认用 PostgreSQL 的 SUBSTRING。[回归](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#regr) |

对有效数值对 (1,3)、(2,5)，另两行分别缺 x 和 y，两种 V9 模式、PG 17.12 与 openGauss A 均返回配对数 2、斜率 2、截距 1，估计 x=4 时 y 为 9。只有一个有效对时斜率为 NULL。Kingbase 两模式的窗口 RANK 返回 bigint。LAG 的第三参数可填补越界，取到前一行真实 NULL 时仍是 NULL。

## GaussDB 集中式 V2.0-8.x

商用资料的版本、类型和兼容条件见各条来源。openGauss 实测单列，商用实例仍由原实施票 1023250 补验。[逐项索引](gaussdb.tsv) · [聚集函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2044.html) · [窗口函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2046.html)

| 专题 ID | 结论及依据 |
| --- | --- |
| `aggregate-1` | 修订。REGR 基于数值对拟合并忽略不完整观测。需要调用已训练模型时另读 predict，核实模型名、特征类型及顺序，结果由模型决定。本篇还含模式受限的 DEFAULT、GROUP_CONCAT 和 KEEP。[PREDICT BY](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0662.html) |
| `aggregate-2` | 保留。总体/样本统计量接受的数值、返回类型和 WM_CONCAT 产品函数同篇。使用样本统计量时需看非空样本量。 |
| `aggregate-layers` | 修订。两级查询先按店求和，再求店均值。集中式还单独限定嵌套聚合的 SELECT 位置。补入行数、非空数、不同非空值数及无分组空集的结果。 |
| `analytics` | 修订。逐行累计须用稳定排序和 ROWS，且保留跨年自然月、多层查询与报表时区示例。 |
| `hll` | 修订。原始键的精确值用 COUNT(DISTINCT)，HLL 概要需要一致的哈希和参数。集中式开发指南的功能页标 int，聚合样例存在小数估值，目标库需核对结果类型。[功能函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2035.html) |
| `hll-aggregate` | 修订。已哈希的键才可送入 hll_add_agg，已有概要用 hll_union_agg 合并，然后读估值。保留五个入参重载、精度及空输入条件。[HLL 聚合](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2036.html) |
| `hll-hash` | 保留。不同键类型有各自的哈希函数并可指定种子。text、bytea、整数和布尔值不能仅因展示相同就当成同一哈希口径。[HLL 哈希](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2033.html) |
| `hll-ops` | 修订。# 取估值，\|\| 可将哈希值加入概要或合并概要。运算符签名与 HLL 类型属于产品专稿，结果在原生 SQL 中取数。[HLL 操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2039.html) |
| `hll-parameters` | 修订。log2m 是桶数的对数。区分小集合 Explicit 和大集合估值，标准误差随桶数变化。[HLL 参数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2034.html) |
| `window` | 修订并列排名检索和原生 SQL 适用位置。除常规窗口外还包括 DELTA、KEEP、RATIO_TO_REPORT、IGNORE/RESPECT NULLS 等有版本和兼容条件的写法。 |

openGauss 5.0.0 A 用整数键 1、1、2 得到精确计数 2 和 HLL 估值 2。首日键 1、2 与次日键 2 的概要合并后仍为 2。hll_cardinality 在该实例返回 double precision。全 NULL 键但有一行时，聚合后基数为 0。零行聚合后取基数为 NULL，直接传入 SQL NULL 概要也为 NULL。显式 hll_empty() 的基数为 0。商用资料未据此推定同一结果。训练模型的预测和大集合误差没有实测。
