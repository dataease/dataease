# 集合、子查询与递归 CTE

> 需要 UNION / INTERSECT / EXCEPT、EXISTS、WITH RECURSIVE、SEARCH 或 CYCLE 时读。

UNION 合并并去重、INTERSECT 取交、EXCEPT 取差。ALL 保留相应的重复次数。各查询按列位置对齐，列数一致、类型可归并。INTERSECT 优先于 UNION 与 EXCEPT。括号指定集合分支自己的 ORDER BY / LIMIT。全局排序使用集合输出列名或位置。

WHERE EXISTS 检查子查询是否有行。NOT EXISTS 适合反连接。IN / ANY / SOME、ALL 与比较运算符结合可检查子查询一列或同宽行值。空集合上 ANY 为 false、ALL 为 true。NOT IN 遇到右侧 NULL 且无匹配可得 NULL。标量子查询取一列，零行为 NULL，超过一行报错。

```sql
WITH RECURSIVE week(n) AS (
  VALUES (1)
  UNION ALL
  SELECT n + 1 FROM week WHERE n < 3
)
SELECT array_agg(n ORDER BY n) FROM week
```

结果为 `{1,2,3}`。锚点与递归项之间用 UNION [ALL]。遍历树时，`SEARCH BREADTH FIRST BY id SET ord` 或 `SEARCH DEPTH FIRST BY id SET ord` 生成排序列，最后 ORDER BY ord。`CYCLE id SET cyclic USING path` 追踪同一路径访问过的键并停止循环分支。

WITH name(cols) AS (...) 把只读中间结果命名。对无副作用的非递归 CTE，MATERIALIZED 强制单独求值，NOT MATERIALIZED 允许与外层合并，重复引用时可能重复计算。数据集只用只读 CTE。WITH 内的写操作、SELECT INTO 与 FOR UPDATE / SHARE 系列会写入或锁定资源。

PostgreSQL 17.12，2026-12-01 核对。[WITH](https://www.postgresql.org/docs/17/queries-with.html) · [集合运算](https://www.postgresql.org/docs/17/queries-union.html) · [子查询](https://www.postgresql.org/docs/17/functions-subquery.html)
