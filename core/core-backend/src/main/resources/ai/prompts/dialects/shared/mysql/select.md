`SELECT [ALL|DISTINCT|DISTINCTROW] expr [AS alias], ...
[FROM table_ref ...] [WHERE predicate]
[GROUP BY key,...] [HAVING predicate]
[WINDOW ...] [ORDER BY ...] [LIMIT ...]`。
没有来源表可省略 FROM 或用 FROM DUAL。`SELECT 2*3 AS units` 返回一行 6。`t.*` 展开指定表的可见列。列别名可用于
GROUP BY、HAVING、ORDER BY。WHERE 用原表达式，或在外层按别名筛选。ALL 保留重复行，DISTINCT 按整个投影去重。WHERE 先保留条件为真的行，HAVING 在聚合后筛组。

`FROM db.t PARTITION (p0,p1)` 可只读指定分区。
