# 集合运算、子查询与递归 CTE

> 合并、求交集、差集，按存在性筛选，或用 WITH RECURSIVE 展开层级时读。

{{shared:mysql/sets}}

8.0.31+ 支持
`INTERSECT [ALL|DISTINCT]` 和 `EXCEPT [ALL|DISTINCT]`，ALL 分别取重复次数的较小值和非负差值。
INTERSECT 比其余两个结合得紧，同优先级从左向右。括号包围分支可局部排序截断。

8.0.19+ `TABLE db.t [ORDER BY ...] [LIMIT ...]` 返回表的行。
`VALUES ROW(1,'A'), ROW(2,'B')` 构造两行，列名从 column_0 起。支持它们的查询位置可组合为
`TABLE t1 UNION ALL TABLE t2`。8.0.22+ 支持括号化查询表达式。需要嵌套 ORDER BY/LIMIT 的确定语义时用
8.0.31+。若编辑器要求 SELECT 入口，可展开成 SELECT 查询。

{{shared:mysql/subqueries}}

### 子查询限制

某些 IN/ALL/ANY/SOME 子查询与 LIMIT 不能直接组合，
可先命名派生表。

### 递归 CTE

{{shared:mysql/recursive-cte}}

递归项限制聚合、窗口、GROUP BY、ORDER BY 和 DISTINCT 等写法。递归深度受
cte_max_recursion_depth 控制，8.0.19+ 可在递归项设 LIMIT。
