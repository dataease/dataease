# Oracle Database 19c 分组、关联与结果粒度

> 多表关联、分组小计、CTE、集合运算或 HAVING 过滤时读。

同结构结果集可用 UNION ALL 保留所有行，MINUS 求差。需要递归层次可用 START WITH … CONNECT BY PRIOR …；普通外连接保留无匹配客户时，把右表筛选放在 ON 内。GROUPING SETS、ROLLUP 和 CUBE 生成多个分组层级，通过 GROUPING 区分汇总 NULL 与实际空值。

```sql
WITH totals AS (SELECT customer_id, SUM(amount) AS total FROM orders GROUP BY customer_id) SELECT t.customer_id, t.total FROM totals t WHERE t.total > 100
```
