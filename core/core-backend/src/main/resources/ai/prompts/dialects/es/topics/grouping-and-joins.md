# Elasticsearch SQL 8.17 分组、关联与结果粒度

> 多表关联、分组小计、CTE、集合运算或 HAVING 过滤时读。

SQL REST 对单个可解析的索引模式做聚合。一个自然月的间隔按日历月分桶，多个时间单位的组合按固定间隔处理时需要核对边界。普通关系 JOIN、任意子查询、窗口 OVER 和 SQL OFFSET 不在这个 8.17 查询面的能力中；部分简单子查询可折叠。

```sql
SELECT HISTOGRAM(order_date, INTERVAL '1' MONTH) AS period, SUM(amount) AS total FROM "orders" GROUP BY period ORDER BY period
```
