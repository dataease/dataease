# 投影、关联、分组与查询块

> 写 SELECT、JOIN、LATERAL、派生表、去重或按维度聚合时读。

{{shared:mysql/select}}

DISTINCT 的 ORDER BY 表达式须与去重后的行相容。FROM 也可写嵌套括号、ODBC 的 { OJ ... } 外连接。`(SELECT ...) AS d [(c1,c2)]` 命名派生表及输出列。

{{shared:mysql/joins}}

{{shared:mysql/left-join}}

MySQL 8.0 无原生 FULL OUTER JOIN。开启 ONLY_FULL_GROUP_BY 时，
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
