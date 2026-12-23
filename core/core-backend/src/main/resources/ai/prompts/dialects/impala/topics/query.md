# Impala SELECT、投影与常量样本

> 构造普通查询、VALUES 小样本、去重投影或决定计算字段是否可以表达整段查询时读。

`SELECT [ALL | DISTINCT] expression [AS alias], ... FROM relation [WHERE predicate] [GROUP BY ...] [HAVING ...] [ORDER BY ...] [LIMIT ...] [OFFSET ...]`。`SELECT *` 或 `alias.*` 展开列。生产查询按需要选择列。`SELECT 1 + 2 AS total` 可独立查询常量。`SELECT DISTINCT region, channel FROM orders` 以整行投影为去重单位。

`VALUES (1 AS id, 'A' AS region), (2, 'B')` 构成两列表达式，每行列数相同，对应列类型兼容。作为 FROM 数据源需括号及别名，例如 `SELECT id FROM (VALUES (1 AS id), (2)) AS q WHERE id > 1` 返回 2。指向已存在视图的名称和表一样用于 FROM。

计算字段编辑器用其支持的函数、运算符和 `[字段名]` 绑定，例如 `[销售额] * 2`。JOIN、WITH、集合运算、窗口规格与分组分页表达整条查询，放在 SQL 编辑器。单源直连 Impala 使用此专题。跨源画布节点查 Calcite 语法。
