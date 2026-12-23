# MySQL 组的自然年月、日期运算与时间边界

2026-12-03 核对五个单源连接器的 17 个专题和 5 份自然月模板。下列检索词用于数据集 SQL 编辑器和计算字段抽屉。两个入口可读取同一产品的原生语法。分组查询在数据集 SQL 执行，逐行公式需按计算字段支持的函数绑定字段、校验和应用。

## 自然月模板

两笔订单的日期分别为 2024-01-02 和 2025-01-02，金额为 10 和 25。按自然年月应得到两组。单独取月份数字时，两行均为整数 1，若按它汇总则一月合计 35。

| 产品 | 本地 `month-bucket.sql` 展开 | 类型、结果与依据 |
| --- | --- | --- |
| MySQL | `DATE_FORMAT(date_column, '%Y-%m')` | 年月文本，8.0.46 得到 2024-01 和 2025-01。零月也能产生文本。 |
| TiDB | `DATE_FORMAT(date_column, '%Y-%m')` | 有效日期同为年月文本。8.5.3 遇零月或零日，本文样例的格式化结果为 NULL。 |
| MariaDB | `DATE_FORMAT(date_column, '%Y-%m')` | 13.0.2 两组的年月文本为 2024-01 和 2025-01。 |
| MongoDB Connector for BI | `DATE_FORMAT(date_column, '%Y-%m')` | 经 mongosqld 2.14.28 的 SQL 预览分别得到两种年月文本。另一次提问的两行分别是 2024-01、1 和 2025-01、1。 |
| StarRocks | `DATE_TRUNC('month', date_column)` | 返回 DATE 或 DATETIME 的月初值。3.5.21 的 Provider 预览分别得到 2024-01-01 和 2025-01-01。 |

MySQL、TiDB、MariaDB 和 MongoDB BI 的产品模板都选用[同一份年月表达式](../../../core/core-backend/src/main/resources/ai/prompts/dialects/shared/mysql/month-bucket.sql)。StarRocks 使用[自己的月初表达式](../../../core/core-backend/src/main/resources/ai/prompts/dialects/starrocks/month-bucket.sql)。各库的专题补充输入类型、不完整日期、时间戳范围及版本条件。

## 专题选用

| 产品 | 专题 ID | 检索词 | 结论与依据 |
| --- | --- | --- | --- |
| MySQL | `date` | 自然年月、零月 | 修订后独立。零月与零日可分别格式化为 2025-00、2025-01，Unix 秒的转换范围取决于版本和平台。 |
| MySQL | `calendar` | DATE_FORMAT | 保留独立稿。名称受 lc_time_names 影响，STR_TO_DATE 需考虑 8.0.35 的合法日期检查，命名时区依赖时区表。 |
| MySQL | `datetime-arithmetic` | 日期运算、TIMESTAMPDIFF | 修订读取条件，保留独立稿。DATEDIFF 比较日期，TIMESTAMPDIFF 按完整单位计数，SYSDATE 受服务器配置影响。 |
| TiDB | `date` | 自然年月、零月 | 修订后独立。提取零月可得 0，示例的零月与零日格式化都得到 NULL。8.5.8 的 Unix 秒转换由 TiDB 实现限定。 |
| TiDB | `calendar` | DATE_FORMAT | 保留独立稿。STR_TO_DATE 对周次及星期格式有解析限制，命名时区依当前实例识别。 |
| TiDB | `datetime-arithmetic` | 日期运算、TIMESTAMPDIFF | 修订读取条件，保留独立稿。列出 TiDB 接受的 SQL_TSI 单位和 NOW 的语句级用法。 |
| MariaDB | `date` | 自然年月 | 修订后独立。1 至 12 限定于有效日期；本次跨年样例未覆盖无效日期。 |
| MariaDB | `ref-date-and-time-functions-1` | 时区、DATE_ADD | 修订后独立。DATE_FORMAT 含可选 locale。FROM_UNIXTIME 标明示例时区，当前时间函数按语句含义描述。 |
| MariaDB | `ref-date-and-time-functions-2` | 时间戳、YEARWEEK | 修订后独立。YEAR 示例返回年份整数，UNIX_TIMESTAMP 无参时返回当前纪元秒数，周号另取决于 mode。 |
| MongoDB BI | `date` | 自然年月 | 修订后独立。例子限定于连接器映射的有效日期，零日期和 Unix 秒边界没有可复用的连接器证据。 |
| MongoDB BI | `ref-date-and-time-functions-1` | 日期运算、DATE_ADD | 修订后独立。依据 BI Connector 2.2 函数清单；日期加、减分别按各自签名说明。 |
| MongoDB BI | `ref-date-and-time-functions-2` | 时区、YEARWEEK | 修订读取条件，保留独立稿。可取 UTC 当前时间，此清单未列 MariaDB 的 UNIX_TIMESTAMP。 |
| StarRocks | `date` | 自然年月 | 保留独立稿，月初为日期或日期时间值。 |
| StarRocks | `ref-date-time-functions-1` | 日期运算、DATE_TRUNC | 修订读取条件，保留独立稿。DATE_TRUNC 保留日期语义，FROM_UNIXTIME 返回 VARCHAR，DATE_DIFF 按首个日期减第二个日期。 |
| StarRocks | `ref-date-time-functions-2` | MONTHS_DIFF | 修订后独立。包含按月差、时间切片、Joda 格式解析；修正 TIMEDIFF 签名的多余引号和 TIME_TO_SEC 说明。 |
| StarRocks | `ref-date-time-functions-3` | TIMESTAMPDIFF | 保留独立稿。含 TO_TERA_DATE、WEEK_ISO，UNIX_TIMESTAMP 可带日期格式参数。 |
| StarRocks | `ref-date-types` | 日期类型 | 修订读取条件，保留独立稿。DATE、DATETIME 的输入范围均按 3.5 手册。 |

## 边界样例和资料基线

- 在 UTC 会话下，MySQL 8.0.46 和 TiDB 8.5.3 的 `MONTH('2025-00-10')`、`MONTH('2025-01-00')`、`DAY('2025-01-00')` 分别为 0、1、0。对零日加一天均返回 NULL。两边的 `DATE_FORMAT(d,'%Y-%m')` 对这两个不完整日期的结果见表。MySQL 允许部分格式符表示零部件；TiDB 8.5.8 的求值器会检查零月和零日。[MySQL 日期提取和格式化](https://dev.mysql.com/doc/refman/8.0/en/date-and-time-functions.html#function_date-format) · [TiDB 8.5.8 格式化实现](https://github.com/pingcap/tidb/blob/v8.5.8/pkg/expression/builtin_time.go#L748-L775)
- 两库的 `FROM_UNIXTIME(1704067200)` 均等于 `FROM_UNIXTIME(1704067200000/1000)`。同一月界时刻从 UTC 转到 −08:00 对应 2023-12-31 16:00:00。在本次实例中，0 秒对应 UTC 1970-01-01 00:00:00，32536771199.999999 秒对应 3001-01-18 23:59:59.999999，32536771200 和 −1 秒均返回 NULL。MySQL 手册对 32 位平台和 8.0.28 之前的版本给出较低上限；其 FROM_UNIXTIME 条目将超上限结果列作 0，本次单参数 SELECT 在 8.0.46 上实际返回 NULL。TiDB v8.5.8 实现明确检查负数与最大整数秒。生产实例还需确认会话时区和版本。[MySQL FROM_UNIXTIME](https://dev.mysql.com/doc/refman/8.0/en/date-and-time-functions.html#function_from-unixtime) · [TiDB 8.5.8 转换实现](https://github.com/pingcap/tidb/blob/v8.5.8/pkg/expression/builtin_time.go#L1586-L1629)
- MariaDB 13.0.2 在 UTC 执行 `FROM_UNIXTIME(1196440219)` 返回 2007-11-30 16:30:19，`YEAR('2007-01-30 21:31:07')` 返回 2007。SQL 实例当前时间测试比较同条语句中的 NOW、CURDATE、CURTIME 及 UNIX_TIMESTAMP。[MariaDB FROM_UNIXTIME](https://mariadb.com/docs/server/reference/sql-functions/date-time-functions/from_unixtime) · [MariaDB YEAR](https://mariadb.com/docs/server/reference/sql-functions/date-time-functions/year)
- 受控的两个场景在已知与未知版本均能按上表词语读取对应全文；跨源使用 Calcite。MongoDB 的资料基线为 BI Connector 2.2 支持清单，mongosqld 的协议兼容号 5.7.12 与连接器版本分别记录。StarRocks 的函数与类型按固定 3.5 手册核对。[MongoDB BI 来源与已有实测](mongo-guide.md) · [StarRocks 3.5 日期截断](https://github.com/StarRocks/starrocks/blob/0f3878282804276a7d0fe9108dc4f49ce59212c3/docs/en/sql-reference/sql-functions/date-time-functions/date_trunc.md) · [StarRocks 实库与公式限制](starrocks-3.5.md)
