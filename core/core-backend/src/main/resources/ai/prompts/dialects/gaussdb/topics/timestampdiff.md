# GaussDB 日期相差单位

> 以指定单位求两个日期时间之差时读。

{{shared:pg/postgresql-first}}

{{shared:pg/interval}}

改写时保留所需单位及取整规则。若等价的 PG 写法仍无法满足要求且已确认 B 模式，可按以下签名尝试。

- `TIMESTAMPDIFF(unit , timestamp_expr1, timestamp_expr2)` → bigint。仅在 B 兼容模式按 unit 返回结束时间减起始时间。设置 `b_format_version=5.7` 且 `b_format_dev_version=s1` 时，数据库将该函数注册为 `b_timestampdiff`。B 模式未启用这两个设置时，注册名为 `timestamp_diff`。例如 `TIMESTAMPDIFF(DAY, DATE '2025-04-01', DATE '2025-04-04')` 预期为 3。
