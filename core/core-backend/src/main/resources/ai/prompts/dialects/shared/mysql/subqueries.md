### Scalar Subqueries

标量子查询要求一列、至多一行，例如 `(SELECT MAX(amount) FROM orders)`。`SELECT (SELECT 3 WHERE 1 = 0) AS value` 返回一行 NULL，子查询产生多行时报错。
`ROW(a,b)` 与 `(a,b)` 都可构造行。`(a,b) IN (SELECT x,y FROM t)` 对应位置比较。

### Subqueries and ALL

`x op ALL (subquery)` 要求所有行都满足比较条件。`SELECT 5 > ALL (SELECT 2 UNION ALL SELECT 3)` 返回 1。
空集上的 ALL 为真。存在使比较为假的行时为假，其余比较中有未知值时结果为 NULL。

### Subqueries and ANY

`x op ANY (subquery)` 有一行满足比较条件即可。`SELECT 2 = ANY (SELECT 2 UNION ALL SELECT 3)` 返回 1。
SOME 是 ANY 的别名。空集上的 ANY 为假，无匹配且有未知比较结果时返回 NULL。
IN 相当于 = ANY，NOT IN 相当于 <> ALL。子查询含 NULL 时 NOT IN 可能得到 UNKNOWN。

### Subqueries and EXISTS

EXISTS 忽略子查询的投影。关联子查询可引用外层别名。
`WHERE EXISTS (SELECT 1 FROM orders o WHERE o.customer_id=c.id)` 保留有订单的外层客户。
改为 NOT EXISTS 则取没有匹配订单的客户，不受无关 NULL 行影响。
若外层是订单，`WHERE EXISTS (SELECT 1 FROM lines l WHERE l.order_id=o.id)` 只取有明细的订单。

### Subqueries and JOINs

即使匹配多笔订单，EXISTS 也只保留每个匹配的外层行一次。改为 INNER JOIN 会为每笔匹配订单输出一行，按客户计数前先确认粒度。
