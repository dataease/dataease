# 窗口排名、累计、分位与前后行

> 求 ROW_NUMBER、并列排名、移动合计、首尾或上一行，或区分分组与窗口时读。

MySQL 8.0 的
`function(...) OVER ([PARTITION BY ...] [ORDER BY ...] [ROWS|RANGE ...])` 保留每行。
可用 `WINDOW w AS (...)`，调用 `OVER w` 或在允许的范围内用 `OVER (w ...)` 扩展。窗口在 WHERE/GROUP
BY/HAVING 之后计算。筛选窗口结果需外层 SELECT。窗口内 ORDER BY 确定排名，输出顺序还需外层 ORDER BY。

```sql
WITH sales AS (SELECT 1 id, 20 v UNION ALL SELECT 2,20 UNION ALL SELECT 3,30)
SELECT id, ROW_NUMBER() OVER (ORDER BY v,id) AS seq,
       RANK() OVER (ORDER BY v) AS place,
       SUM(v) OVER (ORDER BY v,id ROWS UNBOUNDED PRECEDING) AS total
FROM sales ORDER BY id
```

三列结果 seq=1,2,3，place=1,1,3，total=20,40,70。以下例子可替换上例的投影，`w` 指 `(ORDER BY v,id)`。

- `ROW_NUMBER() OVER w` 从 1 起逐行编号，并列顺序需要唯一键。`RANK()` 并列后跳号。
  `DENSE_RANK() OVER (ORDER BY v)` 得 1,1,2。`PERCENT_RANK()` 返回 (rank−1)/(行数−1)，
  单行返回 0。`CUME_DIST()` 按窗口指定方向，返回排在当前行之前或与其并列的行数占分区总行数的比例。
  金额 30、20、20 降序排列，三行的比例依次为 1/3、1、1。
- `NTILE(n) OVER w` 分为最多 n 桶，返回 1 起的桶号，较大的桶在前。`LAG(v[,n[,fallback]])`、
  `LEAD(v[,n[,fallback]]) OVER w` 返回前/后 n 行的值，默认偏移 1，越界默认 NULL。
  `LAG(v,1,0) OVER w` 得 0,20,20。8.0.22+ 偏移为非 NULL 的非负整数字面量、参数或允许的变量，桶数为正整数。
- `FIRST_VALUE(v)`、`LAST_VALUE(v)`、`NTH_VALUE(v,n) OVER w` 返回当前帧内首、末或第 n 个表达式值。
  缺少该行返回 NULL。`NTH_VALUE(v,2) FROM FIRST RESPECT NULLS OVER w` 前一行没有第二个值。仅支持
  FROM FIRST、RESPECT NULLS。需要从末端取值可翻转排序方向。
- `ROWS BETWEEN 2 PRECEDING AND CURRENT ROW` 按行界定近三行。
  `RANGE BETWEEN INTERVAL 7 DAY PRECEDING AND CURRENT ROW` 按单个时间排序键的值界定，
  数字键也可用整数边界。还支持 UNBOUNDED PRECEDING/FOLLOWING、n FOLLOWING 与简写单边界（到 CURRENT ROW）。
  只在合法起止顺序使用。指定 ORDER BY 而省略帧时默认 RANGE 从起点到当前并列组。省略 ORDER BY 默认包含全分区。整组末值需显式
  `ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING`。
- COUNT、SUM、AVG、MIN、MAX、位/统计聚合等可作窗口，窗口模式不支持 DISTINCT。GROUP_CONCAT 不支持 OVER。8.0
  不支持窗口嵌套、GROUPS 帧、EXCLUDE 或 IGNORE NULLS。计算字段需使用编辑器已支持的表达式，完整 OVER 子句应在 SQL
  编辑器表达。

MySQL 8.0.46 · 2026-12-01。
[window-function-descriptions](https://dev.mysql.com/doc/refman/8.0/en/window-function-descriptions.html)
[window-function-concepts](https://dev.mysql.com/doc/refman/8.0/en/window-function-concepts.html)
[window-functions-framespec](https://dev.mysql.com/doc/refman/8.0/en/window-functions-framespec.html)
[window-functions-named-windows](https://dev.mysql.com/doc/refman/8.0/en/window-functions-named-windows.html)
[window-function-restrictions](https://dev.mysql.com/doc/refman/8.0/en/window-function-restrictions.html)
