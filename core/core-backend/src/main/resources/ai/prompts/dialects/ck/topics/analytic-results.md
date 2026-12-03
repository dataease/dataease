# ClickHouse 明细分析与去重结果

> 按组排名、累计金额、并列顺序或去重人数时读。

argMax 用于仅需每组极值对应的一项；需要保留各明细行及累计值时用窗口。rank、dense_rank 与 row_number 有不同并列行为。最终排序需要自己的 ORDER BY。

原生 SQL 表达式：

```sql
sum(amount) OVER (PARTITION BY customer_id ORDER BY order_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
```
