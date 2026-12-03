要保留时间类型，用 `DATE_TRUNC('month', created_at)` 截至月初零点。例如 `date_trunc('month', timestamp '2025-05-19 08:30')` 得到 2025-05-01 00:00。无时区的时间戳已是报表当地时间时直接截断。

带时区的时间点先按业务时区换算，再取年月。用 `created_at AT TIME ZONE 'Asia/Shanghai'` 可得到上海当地的无时区时间。例如 `2024-12-31 16:30+00` 在 UTC 属于 2024-12，在上海属于 2025-01。
`DATE_TRUNC('month', created_at AT TIME ZONE 'Asia/Shanghai')` 得到当地的 2025-01-01 00:00。
