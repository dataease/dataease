# Calcite 行列转换、窗口结果筛选与模式识别

> 把类别转成列、把多列还原为明细、筛选排名，或对连续事件编写模式时读。

PIVOT 在表引用后按 FOR 指定的维度选择 IN 中列出的值，分别计算聚合；其余列成为隐式分组键。UNPIVOT 把若干列的值放到一个度量列，
同时输出来源列名。可用 INCLUDING NULLS / EXCLUDING NULLS 控制空值行。派生表的输出列先在其内部起名，再接 PIVOT /
UNPIVOT。

```sql
SELECT * FROM (SELECT 1 AS k, 2 AS v)
PIVOT (SUM(v) FOR k IN (1 AS k1))
```

本地结果是一列 k1、值为 2。
`SELECT * FROM (SELECT 2 AS a,3 AS b) UNPIVOT (v FOR k IN (a,b))` 得到两行，分别为 (a,
2)、(b,3)。

QUALIFY 在窗口编号产生后筛选行。实测 `SELECT x FROM (VALUES(1),(2)) AS t(x) QUALIFY
ROW_NUMBER() OVER (ORDER BY x)=1` 只返回 1。多个窗口共享条件时，可用 WINDOW 子句声明名称并在 OVER 中引用。

MATCH_RECOGNIZE 是本版本的实验性行模式语法。用 PARTITION BY 划分事件流，ORDER BY 确定顺序，PATTERN
中写相邻变量、分支 |、排列 PERMUTE、排除 {- ... -} 和重复量词 *、+、?、{n,m}。DEFINE 为每个变量写布尔条件。SUBSET
为模式变量分组，WITHIN 对持续时间设上限。MEASURES 的表达式给结果命名，ONE ROW PER MATCH / ALL ROWS PER
MATCH 控制行数，AFTER MATCH SKIP 决定从下一行、匹配结束或指定变量重新搜索。

在 MEASURES 中 FIRST(A.x) 和 LAST(A.x) 取本次匹配中 A 的端点值，CLASSIFIER() 给出变量名，
MATCH_NUMBER() 给出分区内匹配编号。FINAL / RUNNING 控制最终值或截至当前行的值；PREV、NEXT 用于支持导航的模式条件。
对增加行号等普通窗口任务优先使用 OVER。以下样本的 MEASURES 已通过本包的类型校验；本地执行无法计算 A+ 的模式量词。

```sql
SELECT * FROM (SELECT x FROM (VALUES(2),(1),(3)) AS t(x))
MATCH_RECOGNIZE (ORDER BY x MEASURES LAST(A.x) AS m
  ONE ROW PER MATCH AFTER MATCH SKIP PAST LAST ROW
  PATTERN (A+) DEFINE A AS A.x>0)
```

来源为
[Calcite 1.35.0 查询语法](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#grammar)
和
[行模式语法](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#match_recognize)
。宿主版本 1.35.40-de，核对日期 2026-12-01。
