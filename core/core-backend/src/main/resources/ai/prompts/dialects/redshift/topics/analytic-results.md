# Amazon Redshift 明细分析与去重结果

> 按组排名、累计金额、并列顺序或去重人数时读。

对带 ORDER BY 的聚合窗口显式指定 ROWS 帧。QUALIFY 可直接过滤窗口值，例如 SELECT o.* FROM orders o QUALIFY ROW_NUMBER() OVER (PARTITION BY customer_id ORDER BY created_at DESC, order_id DESC)=1。

原生 SQL 表达式：

```sql
SUM(amount) OVER (PARTITION BY customer_id ORDER BY order_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
```
