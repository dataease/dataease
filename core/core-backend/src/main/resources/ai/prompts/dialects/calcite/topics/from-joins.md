# Calcite 表源、多表关联和派生行

> 关联不同数据源的记录，选择内外连接、展开数组或读取表函数结果时读。

表引用可写成 `schema.table [AS alias]`。宿主分配的 schema 名必须来自画布元数据。JAVA 词法按反引号逐级引用标识符。
列名重叠时在投影、过滤与排序里写表别名。派生行 `(VALUES (1,'a'),(2,'b')) AS d(id,v)` 提供两行、两列。

`l INNER JOIN r ON 条件` 只保留满足条件的行对；LEFT、RIGHT、FULL OUTER JOIN 以 NULL 补齐相应侧。
USING(k) 按同名键匹配，NATURAL JOIN 使用所有同名列。CROSS JOIN 生成全部组合。对保留侧需要的行，右侧过滤写在 LEFT
JOIN 的 ON 子句中。将同一过滤挪到 WHERE 可能消掉补空行。

```sql
SELECT l.id, r.v
FROM (VALUES (1), (2)) AS l(id)
LEFT JOIN (VALUES (2,'ok')) AS r(id,v) ON l.id = r.id
ORDER BY l.id
```

结果为 `(1,NULL)`、`(2,'ok')`。一个键若匹配右侧多行，同一左行会出现多次。

`LATERAL (SELECT ...) AS q` 可引用左侧表列。
`UNNEST(array_or_multiset) [WITH ORDINALITY]` 展开集合，序号从 1 开始。
`TABLE(function(...))` 读取已注册表函数。如
`SELECT z FROM (VALUES(2)) AS t(x), LATERAL (SELECT x+1 AS z) AS q` 得到 3。
当前一致性级别拒绝 CROSS APPLY、OUTER APPLY。

`TABLE schema.table` 可作为查询读取整表；投影可用 t.* 或单独列出表达式并 AS 命名。TABLESAMPLE BERNOULLI
/ SYSTEM 根据表和适配器进行抽样，REPEATABLE(seed) 的可重现性也取决于实现。
`table FOR SYSTEM_TIME AS OF t` 需要支持历史快照的表。EXTEND 的附加列声明要求允许该功能的一致性级别；
查询可用字段以实际画布元数据为准。

依据为
[Calcite 1.35.0 Grammar](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#grammar)
。宿主基线 1.35.40-de，检索日期 2026-12-01。
