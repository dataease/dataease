# 投影、关联、分组与查询块

> 写 SELECT、JOIN、LATERAL、派生表、去重或按维度聚合时读。

`SELECT [ALL|DISTINCT|DISTINCTROW] expr [AS alias], ...
[FROM table_ref ...] [WHERE predicate]
[GROUP BY key,... [WITH ROLLUP]] [HAVING predicate]
[WINDOW ...] [ORDER BY ...] [LIMIT ...]`。
没有来源表可省略 FROM 或用 FROM DUAL。`SELECT 2*3 AS units` 返回一行 6。`t.*` 展开指定表的可见列。列别名可用于
GROUP BY、HAVING、ORDER BY。WHERE 用原表达式，或在外层按别名筛选。DISTINCT 按整个投影去重，其 ORDER BY
表达式须与去重后的行相容。

`FROM db.t [PARTITION (p0,p1)] [AS t]` 可指定存在的分区。FROM 也可写嵌套括号、ODBC 的 { OJ ... }
外连接写法，表别名用于区分同一张表的多次引用。`(SELECT ... ) AS d [(c1,c2)]` 命名派生表及输出列。
`t1 [INNER|CROSS] JOIN t2 [ON pred|USING (k,...)]` 获取匹配行或笛卡尔积。逗号连接优先级低。
`LEFT|RIGHT [OUTER] JOIN ... ON ...` 保留一侧未匹配行，另一侧补 NULL。外连接的右表筛选移到 WHERE 可能消除补空行。
`NATURAL [LEFT|RIGHT [OUTER]] JOIN` 使用所有同名列，USING 显式列出共同键。`STRAIGHT_JOIN`
可固定左右读取顺序。普通分析首选显式连接条件。MySQL 8.0 无原生 FULL OUTER JOIN，可将左连接和反向未匹配行 UNION ALL。
下面的查询保留没有已付款订单的客户。

```sql
SELECT c.id, COUNT(o.id) AS paid_orders
FROM customers AS c LEFT JOIN orders AS o
  ON o.customer_id = c.id AND o.status = 'paid'
GROUP BY c.id HAVING COUNT(o.id) < 3
```

每个少于三笔已付款订单的客户返回一行，零笔时计 0。WHERE 过滤原始行，HAVING 过滤分组。开启 ONLY_FULL_GROUP_BY 时，
非聚合项应在分组键中、由键函数决定，或受单值等式约束。`GROUP BY region, city WITH ROLLUP` 另产生按地区小计及总计。
`GROUPING(region, city)` 位掩码最右参数对应低位，可区分汇总 NULL 与真实 NULL。

8.0.14+ 可对每个左侧行求相关结果，例如
`FROM customers c LEFT JOIN LATERAL (SELECT amount FROM orders o
WHERE o.customer_id=c.id ORDER BY amount DESC LIMIT 1) x ON TRUE`
每客户至多一笔最高金额。JSON_TABLE 表函数自身可引用前面的表，前面不再加 LATERAL。
`USE|FORCE|IGNORE INDEX [FOR JOIN|ORDER BY|GROUP BY] (name,...)` 及 `/*+ ... */`
优化器提示依赖索引、版本和执行计划。HIGH_PRIORITY、SQL_SMALL_RESULT、SQL_BIG_RESULT、
SQL_BUFFER_RESULT 是执行选项。SQL_NO_CACHE 在 8.0 无效果。SQL_CALC_FOUND_ROWS 自 8.0.17 弃用，
单独用 COUNT 查询总数。

MySQL 8.0.46 · 2026-12-01。
[select](https://dev.mysql.com/doc/refman/8.0/en/select.html)
[join](https://dev.mysql.com/doc/refman/8.0/en/join.html)
[derived-tables](https://dev.mysql.com/doc/refman/8.0/en/derived-tables.html)
[lateral-derived-tables](https://dev.mysql.com/doc/refman/8.0/en/lateral-derived-tables.html)
[group-by-handling](https://dev.mysql.com/doc/refman/8.0/en/group-by-handling.html)
[group-by-modifiers](https://dev.mysql.com/doc/refman/8.0/en/group-by-modifiers.html)
[index-hints](https://dev.mysql.com/doc/refman/8.0/en/index-hints.html)
[optimizer-hints](https://dev.mysql.com/doc/refman/8.0/en/optimizer-hints.html)
