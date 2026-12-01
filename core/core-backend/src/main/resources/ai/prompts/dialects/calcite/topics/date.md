# 自然年月与月份数字

> 分组自然年月或提取月份数字时读。

按自然年月汇总日期或时间戳列时，用 `{{month_bucket}}` 截断到所属月份的月初，保留年份。例如 2024 年和 2025 年的一月分别落在
2024-01-01、2025-01-01。按此值分组。

取月份数字时，用 `EXTRACT(MONTH FROM date_column)`，返回 1 至 12。不同年份的一月都返回 1。

来源为
[Calcite 1.35.0 日期时间函数](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#datetime-functions)
。宿主版本 1.35.40-de，核对日期 2026-12-01。
