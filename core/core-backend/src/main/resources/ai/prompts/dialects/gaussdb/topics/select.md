# GaussDB 连接、子查询、CTE 与集合运算

> 联表保留未匹配行、查某项是否存在、拼接来源或复用中间结果时读。

{{shared:pg/joins}}

{{shared:pg/subqueries}}

分组键放 GROUP BY，用 WHERE 筛选输入行，用 HAVING 筛选分组结果。

{{shared:pg/sets}}

差集优先用 EXCEPT。若 PG 写法及等价式无法满足需求，再核实实例版本和模式对 MINUS 的支持。TABLE 可直接读取指定表，VALUES 可为只读样例构建内联行集。
