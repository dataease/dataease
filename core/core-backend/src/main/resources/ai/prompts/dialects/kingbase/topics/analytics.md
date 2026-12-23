# KingbaseES 的 DATE_TRUNC 与业务时区

> 按月截断时间戳，或用 AT TIME ZONE 将带时区的订单时间归入报表自然月时读。

{{shared:pg/postgresql-first}}

{{shared:pg/month-timezone}}

KingbaseES V009R001C010 的 PG 模式下，无时区的 timestamp 输入返回 timestamp without time zone。
date 专题给出了日历表分组示例，以及 PG 写法仍无法解决时可用的模式专用方案。
