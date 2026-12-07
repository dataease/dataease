# 表关联、子查询、集合和递归 CTE

> 合并结果、匹配两表、筛选存在的订单、拆分复杂查询或生成递归序列时读。

{{shared:mysql/joins}}

{{shared:mysql/left-join}}

8.5 自建支持解析 LATERAL 但无法按横向派生表执行。自建基线对 JOIN ON 中的子查询有限制。可以把子查询先写成 CTE 并按键 JOIN，或把合适的 EXISTS 谓词写在 WHERE，同时检查外连接保留行的语义。

{{shared:mysql/subqueries}}

### 集合与递归 CTE

{{shared:mysql/sets}}

INTERSECT 为去重交集、EXCEPT 为去重差集。8.5 此两者均不支持 ALL。INTERSECT 结合优先于 UNION 与 EXCEPT，可加括号指定。

{{shared:mysql/recursive-cte}}

递归深度受 cte_max_recursion_depth 限制。上例最后一行改为 `SELECT n FROM seq EXCEPT SELECT 2 ORDER BY n` 得 1、3。计算字段引用当前行或编辑器允许的聚合表达式。
