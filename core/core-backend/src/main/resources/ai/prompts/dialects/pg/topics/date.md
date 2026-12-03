# 自然年月、date_trunc 与月份数字

> 按月汇总、截取自然周、提取月份数字或指定业务时区时读。

按自然年月汇总日期或时间戳列时，用 `{{month_bucket}}` 得到年月文本。例如，2024 年和 2025 年的一月分别得到 `2024-01`、`2025-01`，按此值分成两组。

需要保留时间戳类型时，用 `date_trunc('month', timestamp '2025-05-19 08:30')` 得到 2025-05-01 00:00。季度和周可使用 'quarter' 和 'week'。周从周一开始。取月份数字时，用 `EXTRACT(MONTH FROM date_column)` 得到 1 至 12。PostgreSQL 14 起返回 numeric，早期版本返回 double precision。例如，两个年份的一月都得到 1，十一月得到 11。

带时区的时间戳按会话时区取年月。给定业务时区时可以先用 `created_at AT TIME ZONE 'Asia/Shanghai'` 取得当地钟面，再格式化年月。例如同一时刻 `2024-12-31 16:30+00` 在 UTC 属于 2024-12，在上海属于 2025-01。PostgreSQL 12 起也可用三参 `date_trunc('month', created_at, 'Asia/Shanghai')` 得到对应月初的 timestamptz 时间点。

以上为原生 SQL。计算字段需要使用抽屉支持的公式并绑定日期字段，由明细预览核对取月结果。
