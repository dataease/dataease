# SQL Server 2012 起的稳定分页

> 按日期翻页、用 TOP 或 OFFSET FETCH 限定行数、保留并列行或计算跨页累计时读。

用唯一键排序，再跳过给定的行数。下例先计算所有行的累计金额，再取第二页；结果为 (3,35)、(4,42)。

```sql
SELECT id, SUM(amount) OVER (ORDER BY id ROWS UNBOUNDED PRECEDING) AS total
FROM (VALUES (1,10), (2,5), (3,20), (4,7)) AS s(id,amount)
ORDER BY id OFFSET 2 ROWS FETCH NEXT 2 ROWS ONLY
```

DE 数据集会把查询放进派生表。需要保留全部行时，`ORDER BY id OFFSET 0 ROWS` 也能用于预览。TOP 与 OFFSET/FETCH 分属不同查询块。每组前 N 行可先用 `ROW_NUMBER() OVER (PARTITION BY ... ORDER BY ...)` 编号，再由外层筛选。需要保留第 N 行的全部并列记录时使用 TOP WITH TIES；需要固定页长时用唯一键打破并列。

TOP (n) PERCENT 按比例取行，分数行向上取整。配合 ORDER BY 可明确哪些行应排在前面。
