# PostgreSQL、KingbaseES 与 GaussDB 的年月与时区专题

三种产品的 `month-bucket.sql` 都选用[同一份年月表达式](../../../core/core-backend/src/main/resources/ai/prompts/dialects/shared/pg/month-bucket.sql) `TO_CHAR(date_column, 'YYYY-MM')`。各自的 `date` 专题补充输入类型、返回值、时区、版本和兼容模式条件。两个助手按原 ID 读取展开后的完整专题。

## 按专题维护

2026-12-03 核对下列 16 个本地专题。表中逐项说明整篇保留或修订的依据，各产品函数的逐签名来源见 [PostgreSQL 对照表](pg-17.12.tsv)、[KingbaseES 对照表](kingbase.tsv) 和 [GaussDB 对照表](gaussdb.tsv)。

| 产品与 ID | 检索词 | 归属和核对依据 |
| --- | --- | --- |
| PostgreSQL `date` | 自然年月、月份数字 | 独立修订。模板给出文本年月，DATE 取月份的 EXTRACT 自 14 起返回 numeric，早期为 double precision。带时区时间可先转报表当地时间再格式化，12 起支持按显式时区截断。[12 发布说明](https://www.postgresql.org/docs/release/12.0/) · [14 发布说明](https://www.postgresql.org/docs/release/14.0/) |
| PostgreSQL `operators-datetime` | 时间相减 | 独立修订。DATE 相减得整数天，timestamp 相减得 interval。保留按左右操作数列出的重载，标明固定步长分桶及 AT LOCAL 的版本。[日期与时间运算符](https://www.postgresql.org/docs/17/functions-datetime.html) |
| PostgreSQL `ref-datetime-1` | date_bin、DATE_PART | 独立修订。date_bin（14 起）的步长须为正且不含月或年。date_add / date_subtract（16 起）按指定或会话时区处理日历间隔。[14 发布说明](https://www.postgresql.org/docs/release/14.0/) · [16 发布说明](https://www.postgresql.org/docs/release/16.0/) |
| PostgreSQL `ref-datetime-2` | justify_hours、now | 独立修订。保留 interval 规范化、事务和语句时间来源，区分 AT LOCAL 和固定步长分桶的起始版本。[日期与时间函数](https://www.postgresql.org/docs/17/functions-datetime.html) |
| PostgreSQL `ref-extra-2` | timezone | 独立修订。timezone 的时间戳重载可在当地时间与时间点之间转换，采用会话时区的一参调用对应 17 起的 AT LOCAL。同篇还有 pow 和哈希分区判定。[AT TIME ZONE 与 AT LOCAL](https://www.postgresql.org/docs/17/functions-datetime.html#FUNCTIONS-DATETIME-ZONECONVERT) · [17 发布说明](https://www.postgresql.org/docs/release/17.0/) |
| KingbaseES `date` | 自然年月、月份数字 | 独立修订。模板适用于已核验的 PG 模式。同版 SQL Server 模式的 DATE 不支持该 TO_CHAR 和 EXTRACT，实际报错后可联接日历表按自然月分组，仍用 PG 语法。[同版双模式实测](kingbase-guide.md#相同数据库版本的两种兼容模式) |
| KingbaseES `analytics` | DATE_TRUNC、AT TIME ZONE | 独立修订。PG 模式的带时区时间点先换算成本地时间再取月初；该实例以无时区时间戳存储的当地时间可直接截断。[V8 DATE_TRUNC](https://help.kingbase.com.cn/v8/development/sql-plsql/sql/Function.html#date-trunc) |
| GaussDB `date` | 自然年月、业务时区 | 独立修订。模板提供年月文本，截断提供时间类型的月初键。区分报表时区与会话时区，标明跨年边界示例实际验证的 openGauss 模式。[日期时间类型](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0337.html) |
| GaussDB `date-operators` | 时间相减 | 独立修订。保留时间戳相减得到间隔、间隔乘除与 DATE 兼容条件，增加业务检索词。[时间日期操作符](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2015.html) |
| GaussDB `date-part` | DATE_PART | 独立修订。field 参数是文本，结果是 double precision。对日期提取日历分量，对 interval 取月份返回去除整年后的月数。[date_part](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2019.html) · [返回类型和 interval 示例](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html) |
| GaussDB `datetime-1` | DATE_TRUNC、add_months | 独立保留。包含日期截断以及 adddate、current_timestamp 等受 B 模式设置影响的签名，不能整篇套用 PostgreSQL 的日期函数表。[时间/日期函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html) |
| GaussDB `datetime-2` | dayofmonth、EXTRACT | 独立修订。区分 B 模式 5.7/s1 的 EXTRACT、数据库时区 DBTIMEZONE 和按两个时区换算的 NEW_TIME，注明后两项各自的兼容设置。[时间/日期函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html) |
| GaussDB `datetime-3` | SESSIONTIMEZONE | 独立修订。数据库时区和会话时区可能不同，SESSIONTIMEZONE 读取后者。SYS_EXTRACT_UTC 的无时区输入按会话时区解释，两个调用的适用条件为 A 模式 10c/s2。[时间/日期函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html) |
| GaussDB `datetime-4` | UTC_TIMESTAMP、TZ_OFFSET | 独立修订。TZ_OFFSET 返回指定时区的 UTC 偏移量文本，要求 A 模式 10c/s2。同篇 UTC_TIMESTAMP 有单独的 B 模式条件。[时间/日期函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html) |
| GaussDB `extract` | EXTRACT、月份数字 | 独立修订。常规结果为 double precision；B 模式同时使用 b_format_version=5.7 与 b_format_dev_version=s1 时返回 bigint。[EXTRACT](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2018.html) · [B 模式说明](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2016.html) |
| GaussDB `timestampdiff` | TIMESTAMPDIFF | 独立修订。默认以 PG 语法求时间间隔；等价 PG 写法仍不可用且已确认 B 模式时，可按指定单位计算结束减起始。手册按 5.7/s1 设置区分内部注册名。[TIMESTAMPDIFF](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2017.html) |

## 三种产品的实库对照

| 来源与模板 | 数据与结果 | 输入类型和执行条件 |
| --- | --- | --- |
| PostgreSQL 17.12，`pg/month-bucket.sql` | 两年一月分别得到 2024-01/10、2025-01/25；仅取月份时同组为 1/35。 | 标签为 text。EXTRACT 返回 numeric，DATE_PART 返回 double precision；对空日期取年月或月份结果为 SQL NULL。 |
| KingbaseES V009R001C010，`kingbase/month-bucket.sql` | PG 模式的跨年两组金额为 17、25，取月合组为 1/42；同版 SQL Server 模式的 YEAR(d)、MONTH(d) 在两行样本上得到 (2024, 1, 10)、(2025, 1, 25)。 | PG 模式下标签为 text、EXTRACT 与 DATE_PART 为 double precision，取空值为 SQL NULL。SQL Server 模式的 DATE 调用同一模板报错。 |
| GaussDB 集中式 V2.0-8.x 资料，`gaussdb/month-bucket.sql` | openGauss 5.0.0 A 模式实测得到 2024-01/10、2025-01/25，标签为 text，EXTRACT 与 DATE_PART 为 double precision，取空值为 SQL NULL。 | 商业 GaussDB 集中式 8.x 的执行结果和 B 模式的返回类型待对应实例补验。 |

对同一时刻 `2024-12-31 16:30+00`，PostgreSQL 17.12、KingbaseES 的 PG 模式与 openGauss A 模式均得 UTC 月份 2024-12、上海月份 2025-01。月初的类型取决于具体表达式。PostgreSQL 的三参 date_trunc 返回带时区的时间点，上海月初对应 UTC 的 2024-12-31 16:00。先取上海当地时间再作二参截断，在上述实例得到当地的 2025-01-01 00:00。

两个编辑器的工具都可读取这些原生 SQL 用法。计算字段仍需使用编辑器支持的函数，按实际字段绑定和明细预览验证。

KingbaseES 和 GaussDB 的 SQL 与计算字段助手在所有模式下均优先使用 PostgreSQL。已知实例的兼容模式只限定实际执行条件。若日期格式化函数报错且画布已有月历表，可用左闭右开的区间连接再按日历年月分组；同月多天合并，恰好落在下月第一天的记录只计入下月。上述两种 KingbaseES 模式、PostgreSQL 17.12 和 openGauss 5.0.0 A 模式在同一组数据上均得到 2024-01/17、2024-02/8 和 2025-01/25。等价 PG 写法仍无法满足需求时，再尝试已确认的实际兼容模式专用写法。
