# 表关联、子查询、集合和递归 CTE

> 合并结果、匹配两表、筛选存在的订单、拆分复杂查询或生成递归序列时读。

`FROM a [INNER|CROSS] JOIN b [ON expr|USING (col,...)]`。无条件时为笛卡尔积。INNER 只取匹配行，LEFT/RIGHT [OUTER] JOIN 保留对应一侧并为空缺侧填 NULL；左连接右侧的过滤写在 ON 可保留未匹配行。NATURAL [LEFT|RIGHT] JOIN 使用所有同名字段，显式 USING 可固定匹配键。逗号连接和 STRAIGHT_JOIN 也可解析。FULL OUTER JOIN 可用一次左连与右侧未匹配行 UNION ALL 表达。派生表写 `FROM (SELECT ...) AS d`。8.5 自建支持解析 LATERAL 但无法按横向派生表执行。

标量子查询必须一列、至多一行，空结果为 NULL。IN、NOT IN 遇到候选 NULL 可能返回未知；排除已有关联记录用 NOT EXISTS。EXISTS 检查行是否存在，ANY/SOME 与 ALL 量化比较。`WHERE EXISTS (SELECT 1 FROM lines l WHERE l.order_id=o.id)` 只取有明细订单；标量、行值及关联子查询须保持匹配列数一致。

UNION [DISTINCT] 去重并集，UNION ALL 保留重复；INTERSECT 为去重交集、EXCEPT 为去重差集。8.5 此两者均不支持 ALL。各分支列数相等，按位置合并，名称取首支。INTERSECT 结合优先于 UNION 与 EXCEPT，可加括号指定。对整套结果排序、分页写在最后。

`WITH name[(cols)] AS (SELECT ...), ... SELECT ...` 可引用前面的 CTE。递归种子确定列类型和宽度。用显式 CAST 给路径字符串预留长度；递归分支限制终止范围，受 cte_max_recursion_depth 限制。

~~~sql
WITH RECURSIVE n(i) AS (
  SELECT 1 UNION ALL SELECT i+1 FROM n WHERE i<3
)
SELECT i FROM n EXCEPT SELECT 2 ORDER BY i
~~~

结果依次为 1、3。在 SQL 中组合这些查询。计算字段引用当前行或编辑器允许的聚合表达式。

自建基线对 JOIN ON 中的子查询有限制。可以把子查询先写成 CTE 并按键 JOIN，或把合适的 EXISTS 谓词写在 WHERE，同时检查外连接保留行的语义。
