# GaussDB 集合生成

> 按整数或日期步长生成多行时读。

{{shared:pg/series}}

### generate_series

- `generate_series(start, stop)` 按输入返回 setof int、setof bigint 或 setof numeric。
- `generate_series(start, stop, step)` 指定数值步长，返回类型与数值输入一致。
- `generate_series(start, stop, step interval)` 接受 timestamp 或 timestamp with time zone，分别返回 setof timestamp、setof timestamp with time zone。例如 `SELECT * FROM generate_series(timestamp '2025-01-01 09:00', timestamp '2025-01-01 10:00', interval '30 minutes')` 得到当天 09:00、09:30、10:00 的三个时间戳。

### gs_search_function_with_name

- `gs_search_function_with_name(funcname cstring)` → setof oid。列出同名函数的 OID，存在重载时可能返回多行。
