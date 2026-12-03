# KingbaseES V8 明细分析与去重结果

> 按组并列排名、逐行累计、同分排序或精确去重人数时读。

RANK 保留并列并跳号，DENSE_RANK 保留并列并连续编号，ROW_NUMBER 每行唯一。需要每组最新一条时在子查询编号，再按 rn=1 过滤。

按订单号逐行累计时，order_id 须在客户内确定唯一顺序。
若按金额并列排名，只按金额排序，保留并列。金额 10、10、25 按升序的 RANK 为 1、1、3，DENSE_RANK 为 1、1、2。
精确去重人数使用 `COUNT(DISTINCT customer_id)`，不计 NULL。

原生 SQL 中的累计表达式

```sql
SUM(amount) OVER (PARTITION BY customer_id ORDER BY order_id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW)
```

计算字段助手可用普通聚合公式 `SUM([金额])`，值按图表分组计算。逐行累计和排名需要数据集原生 SQL 的 OVER 子句。
