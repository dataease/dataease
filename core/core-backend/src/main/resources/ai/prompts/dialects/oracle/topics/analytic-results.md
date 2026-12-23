# Oracle Database 19c 明细分析与去重结果

> 按组排名、累计金额、并列顺序或去重人数时读。

按部门找最新订单可在子查询中计算 ROW_NUMBER() OVER (PARTITION BY department_id ORDER BY created_at DESC, order_id DESC)，外层筛选 rn=1。LAG 与 LEAD 在同一分区内查前后行，越界时默认返回 NULL。

原生 SQL 表达式：

```sql
SUM(amount) OVER (PARTITION BY customer_id ORDER BY order_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
```
