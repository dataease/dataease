# Impala 子查询、CTE 与集合运算

> 查询匹配关系、嵌套聚合、临时命名结果、递归边界、合并交集或差集时读。

`WITH name AS (query), next_name AS (query) SELECT ...` 将命名查询限于当前语句。后续项可使用前面的名称。Impala 4.5.0 的 WITH 只支持非递归查询。FROM 内联视图写成 `FROM (SELECT ...) AS x`。单值标量子查询选一列并保证至多一行。在投影中可用独立的单值聚合。相关 EXISTS、NOT EXISTS、IN、NOT IN 可在 WHERE 中使用，相关条件明确限定内外表别名。`NOT IN` 的候选集含 NULL 时会得到未知值。排除“存在匹配行”用 NOT EXISTS 或 LEFT ANTI JOIN。

`UNION ALL` 纵向合并且保留重复，`UNION [DISTINCT]` 去重。`INTERSECT [DISTINCT]` 取共同的行，`EXCEPT [DISTINCT]` 或 `MINUS [DISTINCT]` 取左边独有的行。4.5.0 只有 UNION 接受 ALL。集合两端的列按位置对应，数量相同，类型兼容。复杂集合类型不参与集合操作。括号明确混合运算的分组，对最终结果排序与分页时将集合包装成内联视图。

```sql
WITH paid AS (SELECT id FROM (VALUES (1 AS id), (1), (2)) AS p)
SELECT id FROM paid EXCEPT SELECT 2
```

预期只返回 1。
