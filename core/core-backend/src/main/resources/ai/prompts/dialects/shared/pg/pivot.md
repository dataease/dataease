固定渠道的行转列优先使用 PostgreSQL 条件聚合，按店合计两个渠道的金额。某店没有对应渠道时，该列为 SQL NULL。

```sql
SELECT shop, SUM(CASE WHEN channel = 'web' THEN amount END) AS web,
       SUM(CASE WHEN channel = 'store' THEN amount END) AS store
FROM sales GROUP BY shop
```
