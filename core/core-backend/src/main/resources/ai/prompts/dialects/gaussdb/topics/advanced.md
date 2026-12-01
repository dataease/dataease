# GaussDB 层次查询、指定分区及行列互换

> 沿组织树查上下级、读取单个分区、PIVOT 或 UNPIVOT时读。

组织表 org(id, parent_id, label) 以 parent_id IS NULL 的节点为起点。PRIOR 指向父行，将父行主键与当前行的 parent_id 对齐。LEVEL 给出深度，ORDER SIBLINGS BY 只排同一父节点的孩子。

```sql
SELECT id, parent_id, LEVEL, SYS_CONNECT_BY_PATH(label, '/') AS path
FROM org
START WITH parent_id IS NULL
CONNECT BY NOCYCLE PRIOR id = parent_id
ORDER SIBLINGS BY label, id
```

CONNECT_BY_ISLEAF 标记叶节点，与 NOCYCLE 一起使用 CONNECT_BY_ISCYCLE 可观察环。普通关系递归也可先建立 WITH RECURSIVE 的种子行再用 UNION ALL 扩展；必须保证递归终止。

对有已知分区名的表可用 `SELECT order_id FROM orders PARTITION (p202501)`。分区名是物理对象名，应从实际元数据取得。计划提示写在 SELECT 后的提示注释内，其适用条件取决于计划和统计信息。

行转列用 `SELECT * FROM sales PIVOT (SUM(amount) FOR channel IN ('web','store'))`。输入为 shop、channel、amount 时按 shop 输出两个渠道的金额列。列转行用 `SELECT * FROM by_shop UNPIVOT (amount FOR channel IN (web,store))`。需要附加扩展的 crosstab 以动态查询为输入；编辑器中优先使用固定投影的 PIVOT 或条件聚合。

[分区查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1703.html) · [层次查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1706.html) · [行转列与列转行](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1708.html) · [Hint查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1711.html) · [数据透视函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0414.html)
