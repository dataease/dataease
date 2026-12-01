# 集合运算、子查询与递归 CTE

> 合并、求交集、差集，按存在性筛选，或用 WITH RECURSIVE 展开层级时读。

`left UNION [ALL|DISTINCT] right` 默认去重，ALL 保留重复。8.0.31+ 支持
`INTERSECT [ALL|DISTINCT]` 和 `EXCEPT [ALL|DISTINCT]`，ALL 分别取重复次数的较小值和非负差值。
INTERSECT 比其余两个结合得紧，同优先级从左向右。各分支列数相同，相应列按兼容类型合并，输出列名取第一支。最外层 ORDER BY/LIMIT 控制全体。
括号包围分支可局部排序截断。`SELECT 2 AS n UNION ALL SELECT 2` 得两行 2，改用 UNION 得一行。

8.0.19+ `TABLE db.t [ORDER BY ...] [LIMIT ...]` 返回表的行。
`VALUES ROW(1,'A'), ROW(2,'B')` 构造两行，列名从 column_0 起。支持它们的查询位置可组合为
`TABLE t1 UNION ALL TABLE t2`。8.0.22+ 支持括号化查询表达式。需要嵌套 ORDER BY/LIMIT 的确定语义时用
8.0.31+。若编辑器要求 SELECT 入口，可展开成 SELECT 查询。

标量 `(SELECT MAX(amount) FROM orders)` 返回一个值，无结果行为 NULL，多行报错。`ROW(a,b)` 与 `(a,b)`
都可构造行。`(a,b) IN (SELECT x,y FROM t)` 对应位置比较。`x op ANY (subquery)` 与 SOME 等价，
`ALL` 要求所有结果满足。空集上 ANY 为假、ALL 为真。IN 相当于 = ANY，NOT IN 相当于 <> ALL。子查询含 NULL 时 NOT
IN 可能得到 UNKNOWN。
`WHERE NOT EXISTS (SELECT 1 FROM orders o WHERE o.customer_id=c.id)` 返回没有匹配订单的客户，
不受无关 NULL 行影响。EXISTS 忽略子查询的投影。关联子查询可引用外层别名。某些 IN/ALL/ANY/SOME 子查询与 LIMIT 不能直接组合，
可先命名派生表。

`WITH [RECURSIVE] name [(cols)] AS (query), ... SELECT ...` 将关系限定在一条语句中，后一个 CTE
可引用较早的 CTE。递归项引用自己，显式写终止条件。列类型由非递归种子确定，增长的字符串应在种子中 CAST 到足够长度。

```sql
WITH RECURSIVE seq(n) AS (
  SELECT 1 UNION ALL SELECT n + 1 FROM seq WHERE n < 3
)
SELECT n FROM seq ORDER BY n
```

返回 1、2、3。递归项限制聚合、窗口、GROUP BY、ORDER BY 和 DISTINCT 等写法。递归深度受
cte_max_recursion_depth 控制，8.0.19+ 可在递归项设 LIMIT。UNION DISTINCT 去重依据整行，
路径或深度列变化时仍须主动终止。

MySQL 8.0.46 · 2026-12-01。
[set-operations](https://dev.mysql.com/doc/refman/8.0/en/set-operations.html)
[parenthesized-query-expressions](https://dev.mysql.com/doc/refman/8.0/en/parenthesized-query-expressions.html)
[table](https://dev.mysql.com/doc/refman/8.0/en/table.html)
[values](https://dev.mysql.com/doc/refman/8.0/en/values.html)
[subqueries](https://dev.mysql.com/doc/refman/8.0/en/subqueries.html)
[with](https://dev.mysql.com/doc/refman/8.0/en/with.html)
