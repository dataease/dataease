# StarRocks 3.5 自然年月与月份数字

> 按年月汇总、比较跨年一月或提取月份数字时读。

{{shared:mysql/month}}

在 SELECT 与 GROUP BY 同时使用 `{{month_bucket}}`，结果为月初的 DATE 或 DATETIME，示例的日期分别为 `2024-01-01`、`2025-01-01`。
