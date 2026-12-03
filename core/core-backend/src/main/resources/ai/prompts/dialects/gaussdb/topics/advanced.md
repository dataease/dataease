# GaussDB 层次查询、指定分区及行列互换

> 沿组织树查上下级、读取单个分区、PIVOT 或 UNPIVOT时读。

在 DataEase 的所有兼容模式下，树查询先用 PostgreSQL 的 WITH RECURSIVE，由种子行开始，用 UNION ALL 沿父子键扩展，并设置终止条件。若需求依赖以下层次查询专用能力且 PG 写法无法满足，再核实版本和模式。组织表 org(id, parent_id, label) 以 parent_id IS NULL 的节点为起点。PRIOR 指向父行，将父行主键与当前行的 parent_id 对齐。LEVEL 给出深度，ORDER SIBLINGS BY 只排同一父节点的孩子。

```sql
SELECT id, parent_id, LEVEL, SYS_CONNECT_BY_PATH(label, '/') AS path
FROM org
START WITH parent_id IS NULL
CONNECT BY NOCYCLE PRIOR id = parent_id
ORDER SIBLINGS BY label, id
```

CONNECT_BY_ISLEAF 标记叶节点，与 NOCYCLE 一起使用 CONNECT_BY_ISCYCLE 可观察环。

对有已知分区名的表可用 `SELECT order_id FROM orders PARTITION (p202501)`。分区名是物理对象名，应从实际元数据取得。计划提示写在 SELECT 后的提示注释内，其适用条件取决于计划和统计信息。

固定渠道的行转列优先使用 PostgreSQL 条件聚合，例如 `SELECT shop, SUM(CASE WHEN channel='web' THEN amount END) AS web, SUM(CASE WHEN channel='store' THEN amount END) AS store FROM sales GROUP BY shop`。固定列转行用 `SELECT shop, 'web' AS channel, web AS amount FROM by_shop UNION ALL SELECT shop, 'store', store FROM by_shop`。两个渠道都会保留，需要排除空值时在外层筛选 `amount IS NOT NULL`。

若 PostgreSQL 写法仍无法满足需求，再确认版本和兼容模式是否支持原生行列转换。
集中式版本收录 `PIVOT (SUM(amount) FOR channel IN ('web','store'))`
和 `UNPIVOT (amount FOR channel IN (web,store))`。使用 crosstab 还需实例已启用相应扩展。
