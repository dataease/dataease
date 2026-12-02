# Apache Doris 3.x 明细分析与去重结果

> 按组排名、累计金额、并列顺序或去重人数时读。

需要每组前二名，在内层计算 ROW_NUMBER，再在外层筛选。用 RANK 时并列项可能使前二名超过两行。窗口 ORDER BY 确定计算顺序；展示排序需在最终 SELECT 声明。

原生 SQL 表达式：

```sql
SUM(amount) OVER (PARTITION BY customer_id ORDER BY order_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
```
