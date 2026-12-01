# GaussDB 日期相差单位

> 以指定单位求两个日期时间之差时读。

- `TIMESTAMPDIFF(unit , timestamp_expr1, timestamp_expr2)` → bigint。含 B 兼容限定条件。仅限 B 模式。按 unit 返回结束时间减起始时间。B 5.7/s1 注册为 b_timestampdiff，其余配置按手册核对 timestamp_diff。例如 `TIMESTAMPDIFF(DAY, DATE '2025-04-01', DATE '2025-04-04')` 预期为 3。

[华为云 GaussDB 集中式 V2.0-8.x · TIMESTAMPDIFF](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2017.html)
