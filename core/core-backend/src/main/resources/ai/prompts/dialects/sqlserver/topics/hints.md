# 表提示、连接提示与查询选项

> 解释已有查询中的 OPTION、索引提示、重编译或递归次数限制时读。

OPTION 位于最外层 SELECT 的末尾。一个查询块的多项提示写在同一对括号内。在直接执行的 T-SQL 中，`OPTION (MAXRECURSION 5)` 可放在消费递归 CTE 的最外层 SELECT 末尾。MAXRECURSION 取 0 到 32767，0 表示不设该上限。DE 数据集预览会将用户查询包进派生表，在其中写 OPTION 会报错。层数有界时，用递归成员的 WHERE 明确终止条件，例如查询专题的三行示例。
INNER HASH JOIN、LOOP JOIN、MERGE JOIN 可以指定连接算法，表源后 WITH (INDEX(...)) 指定现有索引。提示依赖索引、版本和执行计划。NOLOCK/READUNCOMMITTED 可能读到脏数据或重复、漏掉行，不能作为精确报表的读一致性保证。
