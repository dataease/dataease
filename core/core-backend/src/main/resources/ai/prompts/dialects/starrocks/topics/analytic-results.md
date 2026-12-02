# StarRocks 3.5 明细分析与去重结果

> 按组排名、累计金额、并列顺序或去重人数时读。

按日期找每组最后一单时，用 ROW_NUMBER 分区并在排序中增加唯一订单号。在外层筛选行号，避免把普通 WHERE 谓词与窗口结果混用；窗口帧中的当前行由窗口 ORDER BY 决定。

原生 SQL 表达式：

```sql
SUM(amount) OVER (PARTITION BY customer_id ORDER BY order_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
```
