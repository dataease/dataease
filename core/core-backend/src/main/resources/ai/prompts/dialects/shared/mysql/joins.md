`FROM a [INNER|CROSS] JOIN b [ON expr|USING (col,...)]` 无条件时为笛卡尔积。RIGHT [OUTER] JOIN 保留右侧未匹配行，左侧列补 NULL。
NATURAL [LEFT|RIGHT [OUTER]] JOIN 用全部同名字段，显式 ON 或 USING 可固定匹配键。
逗号连接优先级低。STRAIGHT_JOIN 可指定连接次序。需要 FULL OUTER JOIN 时可将左连接与右侧未匹配行 UNION ALL。
同表多次引用时用不同别名，派生表写 `FROM (SELECT ...) AS d`。
