COALESCE 从左到右取首个非 NULL 值，例如 `COALESCE(discount, 0)`。只有业务上把缺失金额记为零时才补零。NULLIF 在两值相等时返回 NULL。计算比率可用 `CAST(sales AS numeric) / NULLIF(units, 0)`，保留小数并处理零分母。

```sql
SELECT CAST(3 AS numeric) / NULLIF(2, 0) AS ratio,
       CAST(3 AS numeric) / NULLIF(0, 0) AS missing_ratio
```

结果依次为 1.5 和 SQL NULL。
