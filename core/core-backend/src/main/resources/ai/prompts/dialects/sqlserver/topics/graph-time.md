# 时间表、图模式、全文检索和评分

> 查历史时点、图边/节点、最短路径、全文索引或已有预测模型时读。

系统版本化时态表适用 FOR SYSTEM_TIME AS OF、FROM ... TO、BETWEEN ... AND、CONTAINED IN 或 ALL。时点按 UTC 解释。例如 `SELECT price FROM dbo.Product FOR SYSTEM_TIME AS OF '2025-01-01T00:00:00' WHERE id=7` 返回该时刻有效的记录。TABLESAMPLE SYSTEM (n PERCENT) 按页抽样，行数近似。
图表中通过 `WHERE MATCH(p-(e)->q)` 匹配节点关系，使用节点与边表别名。2019 起 SHORTEST_PATH 搭配 FOR PATH，路径内聚合用 WITHIN GROUP (GRAPH PATH)。LAST_NODE 用于连接重复路径终点。图标识函数分解或构造对象与图元素 ID。
CONTAINS 指定词形、前缀或邻近条件，FREETEXT 按自然语言查找。需要目标列存在全文索引。CONTAINSTABLE、FREETEXTTABLE 还返回 [KEY] 和 RANK，需要按全文唯一键连回原表。语义搜索表值函数另外要求启用统计语义索引。PREDICT(MODEL=...,DATA=...) WITH (...) 依赖支持的模型格式和匹配的输入列。
