# GaussDB 连接、子查询、CTE 与集合运算

> 保留未匹配行、查某项是否存在、拼接来源或复用中间结果时读。

LEFT JOIN 保留左侧全部记录。若要保留当月没有订单的客户，把右表的日期条件放在 ON 中。客户有多笔订单时，单纯的 JOIN 会有多条匹配记录。只需确认是否下过单可使用 EXISTS。

```sql
WITH clients(id) AS (VALUES (1), (2)),
     orders(client_id, amount) AS (VALUES (1, 8), (1, 4))
SELECT c.id, COUNT(o.client_id) AS orders, COALESCE(SUM(o.amount), 0) AS total
FROM clients c LEFT JOIN orders o ON o.client_id = c.id
GROUP BY c.id ORDER BY c.id
```

样本输出 (1,2,12)、(2,0,0)。COUNT(*) 在第二组计入保留的空匹配行。INNER JOIN 只留匹配项；FULL JOIN 还保留两边各自未匹配的行；CROSS JOIN 的行数是两边行数之积。

用 `WHERE EXISTS (SELECT 1 FROM orders o WHERE o.client_id = c.id)` 检查匹配。NOT IN 的右侧含 NULL 时可能得到未知值。标量子查询需返回至多一行。分组键放 GROUP BY，用 WHERE 筛选输入行，用 HAVING 筛选分组结果。

集合运算按列位置对齐，分支应具有相同列数及可合并的类型。`SELECT 1 UNION ALL SELECT 1` 保留两行，UNION 保留一行。INTERSECT 取交集，EXCEPT 或 MINUS 取差集。多个操作符混用时以括号明确顺序。对合成结果排序或分页，用外层 ORDER BY。TABLE 可直接读取指定表；VALUES 可为只读样例构建内联行集。

[简单查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1699.html) · [条件查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1700.html) · [分组查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1701.html) · [连接查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1704.html) · [子查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1705.html) · [复合查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1707.html) · [简化版查询](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-1710.html) · [VALUES](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-0701.html)
