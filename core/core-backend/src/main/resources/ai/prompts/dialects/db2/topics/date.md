# IBM Db2 LUW 11.5 自然年月与月份数字

> 按年月汇总、比较跨年一月或提取月份数字时读。

按自然月分组时，在 SELECT 与 GROUP BY 同时使用 `{{month_bucket}}`，返回年月文本。2024 年 1 月和 2025 年 1 月分为两组。

原生 SQL 的 `MONTH(date_column)` 对这两行均返回 1，取值范围 1 至 12。仅用该数字分组会合并不同年份。

### 跨年验算

```sql
WITH sales(d, amount) AS (
  VALUES (DATE('2024-01-08'), 10), (DATE('2025-01-09'), 25)
)
SELECT VARCHAR_FORMAT(d,'YYYY-MM') AS month_key, SUM(amount) AS total
FROM sales
GROUP BY VARCHAR_FORMAT(d,'YYYY-MM')
ORDER BY month_key
```

应依次得到 ('2024-01',10)、('2025-01',25)。计算字段若需要逐行月份数字，两个日期的月份都是 1。
