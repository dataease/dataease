# Amazon Redshift 分组、关联与结果粒度

> 多表关联、分组小计、CTE、集合运算或 HAVING 过滤时读。

WITH 可定义非递归或递归子查询。EXCEPT 与 INTERSECT 比较兼容类型的对应列；UNION ALL 不去重。外部 Spectrum 表依赖外部 schema、目录与读取权限。DISTKEY 和 SORTKEY 影响物理执行，不决定结果行顺序。

```sql
SELECT customer_id, SUM(amount) AS total FROM orders GROUP BY GROUPING SETS ((customer_id), ())
```
