# KingbaseES PG 兼容模式下的自然年月与月份数字

> 按年月汇总、比较跨年一月、提取月份数字，或排查 TO_CHAR 的兼容模式差异时读。

DataEase 的 KingbaseES Provider、SQL 助手和计算字段助手在所有实例模式下都优先使用 PostgreSQL（PG）语法。模式影响表达式的执行能力。

按自然月分组时，在 SELECT 与 GROUP BY 同时使用 `{{month_bucket}}`，返回年月文本。2024 年 1 月和 2025 年 1 月分为两组。

PG 模式实测原生 SQL 的 `EXTRACT(MONTH FROM date_column)` 对这两行均返回 1，
返回类型为 double precision，取值范围 1 至 12。仅用该数字分组会合并不同年份。

在 KingbaseES V009R001C010 的 PG 模式下，三笔金额按自然月汇总得到 2024-01 合计 17、2025-01 合计 25。
同版本的 SQL Server 兼容模式对 DATE 字段执行该 `TO_CHAR` 和 `EXTRACT` 写法均报错。
若实例报错，先核对字段类型和函数参数，尝试实例支持、与原分组语义等价的 PG 写法。
例如已有每月一行的日历表时，用 `o.d >= m.month_start AND o.d < m.next_month_start` 联表，
按日历表的年月分组；先确认实际表名和列名。
若等价的 PG 写法仍无法完成分组，并且已确认是上述 SQL Server 兼容模式，
原生 SQL 可用 `YEAR(d)` 和 `MONTH(d)` 两列同时分组。
实测两年一月得到 (2024, 1) 和 (2025, 1)。

计算字段的日期表达式需使用编辑器支持的函数，并在抽屉绑定实际字段、校验明细。
