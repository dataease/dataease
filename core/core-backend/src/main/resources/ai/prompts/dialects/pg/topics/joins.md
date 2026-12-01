# 连接、行来源与抽样

> 组合多表、补齐缺失行、LATERAL、ROWS FROM、WITH ORDINALITY 或 TABLESAMPLE 时读。

FROM 可读取表、视图、只读 CTE、子查询、VALUES 和返回集合的函数。关系别名隐藏原表名。给派生列命名以便引用。普通表含继承子表，`ONLY parent` 限制为父表。TABLE name 是读取所有列的简写。

`a [INNER] JOIN b ON predicate` 保留匹配对。LEFT / RIGHT / FULL [OUTER] JOIN 对缺失一侧补 NULL。过滤右侧可选行的条件放在 LEFT JOIN 的 ON 内，可保留左侧所有行。USING (key) 合并同名键。PG 支持为 USING 的合并列取别名。NATURAL 使用两边所有同名列。显式键能避免新增同名字段改变业务含义。CROSS JOIN 得到笛卡尔积。

```sql
SELECT o.id, d.code, d.pos
FROM (VALUES (31, ARRAY['A','B']), (32, ARRAY[]::text[])) AS o(id, codes)
LEFT JOIN LATERAL unnest(o.codes) WITH ORDINALITY AS d(code,pos) ON true
ORDER BY o.id, d.pos
```

三行依次为 (31,A,1)、(31,B,2)、(32,NULL,NULL)。LATERAL 子查询可读取左侧当前行。FROM 中函数参数可以直接引用左表。ROWS FROM(f(),g()) 并列对齐各集合，较短集合用空值补齐。WITH ORDINALITY 加从 1 开始的 bigint 序号。`SELECT * FROM orders TABLESAMPLE BERNOULLI(2) REPEATABLE(42)` 逐行抽约 2%。SYSTEM 按块抽样，行分布不均时结果可能偏斜。重复种子用于同一数据状态的比较。

PostgreSQL 17.12，2026-12-01 核对。[表表达式](https://www.postgresql.org/docs/17/queries-table-expressions.html) · [SELECT](https://www.postgresql.org/docs/17/sql-select.html)
