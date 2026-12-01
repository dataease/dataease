# 自然年月与月份数字

> 按自然年月分组、提取月份、比较跨年同月或换算 Unix 秒与毫秒时读。

对 date、datetime 或 datetime2 列用 `{{month_bucket}}` 生成定长的 YYYY-MM。请在投影和 GROUP BY 中使用相同表达式。若需要日期类型，SQL Server 2022 的 `DATETRUNC(month, date_column)` 返回同类型的月初。
`MONTH(date_column)` 只给出 1 到 12。对 2024-01 和 2025-01 按它汇总会得到同一组。datetimeoffset 先按业务时区统一时间，再分月。

    SELECT CONVERT(char(7), d, 126) AS ym, SUM(amount) AS amount
    FROM (VALUES (CAST('20240102' AS date), 10), (CAST('20250103' AS date), 25)) AS v(d, amount)
    GROUP BY CONVERT(char(7), d, 126)
    ORDER BY ym

结果为 2024-01 金额 10，2025-01 金额 25。Unix 秒以 UTC 的 1970-01-01 为原点。2022 的 DATEADD 增量为 int，毫秒 bigint 拆成天和日内毫秒后分别加到 datetime2 上。
