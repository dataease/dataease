# KingbaseES V8 明细分析与去重结果

> 按组排名、累计金额、并列顺序或去重人数时读。

RANK 保留并列并跳号，DENSE_RANK 保留并列并连续编号，ROW_NUMBER 每行唯一。需要每组最新一条时在子查询编号，再按 rn=1 过滤。

原生 SQL 表达式：

```sql
SUM(amount) OVER (PARTITION BY customer_id ORDER BY order_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
```
