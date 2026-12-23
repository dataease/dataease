# KingbaseES PG 兼容模式下的自然年月与月份数字

> 按年月汇总、比较跨年一月、提取月份数字，或排查 TO_CHAR 的兼容模式差异时读。

{{shared:pg/postgresql-first}}

{{shared:pg/month}}

KingbaseES 的 DataEase Provider 按 PostgreSQL 方言生成表达式。V009R001C010 的 PG 兼容模式实测，EXTRACT 对两年一月均返回 1，类型为 double precision，三笔金额按自然月汇总得到 2024-01 合计 17、2025-01 合计 25。
同版本的 SQL Server 兼容模式对 DATE 字段执行该 `TO_CHAR` 和 `EXTRACT` 写法均报错。
可尝试等价的 PG 分组。例如已有每月一行的日历表时，用 `o.d >= m.month_start AND o.d < m.next_month_start` 联表，
按日历表的年月分组。先确认实际表名和列名。
若等价的 PG 写法仍无法完成分组，并且已确认版本和上述 SQL Server 兼容模式，
原生 SQL 可用 `YEAR(d)` 和 `MONTH(d)` 两列同时分组。
实测两年一月得到 (2024, 1) 和 (2025, 1)。
