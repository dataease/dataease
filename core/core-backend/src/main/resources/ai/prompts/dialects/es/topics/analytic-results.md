# Elasticsearch SQL 8.17 明细分析与去重结果

> 按组排名、累计金额、并列顺序或去重人数时读。

SQL 对应近似基数聚合。对账需要精确去重时不能把该指标当成精确人数。FIRST、LAST 按排序字段选择值；排序字段并列时须确认结果是否满足业务要求。

原生 SQL 表达式：

```sql
COUNT(DISTINCT customer_id)
```
