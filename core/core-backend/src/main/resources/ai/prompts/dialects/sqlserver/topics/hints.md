# 表提示、连接提示与查询选项

> 解释已有查询中的 OPTION、索引提示、重编译或递归次数限制时读。

OPTION 位于最外层 SELECT 的末尾。一个查询块的多项提示写在同一对括号内。递归 CTE 示例 `WITH x(n) AS (SELECT 1 UNION ALL SELECT n+1 FROM x WHERE n<3) SELECT n FROM x OPTION (MAXRECURSION 5)` 返回三个数。MAXRECURSION 取 0 到 32767，0 表示不设该上限。
INNER HASH JOIN、LOOP JOIN、MERGE JOIN 可以指定连接算法，表源后 WITH (INDEX(...)) 指定现有索引。提示依赖索引、版本和执行计划。NOLOCK/READUNCOMMITTED 可能读到脏数据或重复、漏掉行，不能作为精确报表的读一致性保证。
