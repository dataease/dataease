# KingbaseES 的 DATE_TRUNC 与业务时区

> 按月截断时间戳，或用 AT TIME ZONE 将带时区的订单时间归入报表自然月时读。

`DATE_TRUNC('month', created_at)` 截至月初零点。在 KingbaseES V009R001C010 的 PG 模式，
无时区的 timestamp 输入返回 timestamp without time zone。

若 created_at 是带时区的时间点，先转为报表所在地的时间，再取月初。
例如 `DATE_TRUNC('month', created_at AT TIME ZONE 'Asia/Shanghai')`
将 `2024-12-31 16:30+00` 归入上海的 2025-01，得到当地的 2025-01-01 00:00。
原始列已是上海当地的无时区时间戳时，直接截断即可。

两助手在所有模式下都优先使用 PostgreSQL 语法。若实例报错，核对字段类型和参数，再尝试等价的 PG 写法。
date 专题给出了日历表分组示例，以及 PG 写法仍无法解决时可用的模式专用方案。
