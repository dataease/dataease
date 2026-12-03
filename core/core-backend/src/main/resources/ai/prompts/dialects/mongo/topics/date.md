# MongoDB Connector for BI 自然年月与月份数字

> 按年月汇总、比较跨年一月或提取月份数字时读。

按自然月分组时，在 SELECT 与 GROUP BY 同时使用 `{{month_bucket}}`，返回年月文本。2024 年 1 月和 2025 年 1 月分为两组。

原生 SQL 的 `MONTH(date_column)` 对这两行均返回 1。此例使用连接器映射出的有效日期列，月份数字为 1 至 12。仅用该数字分组会合并不同年份。
