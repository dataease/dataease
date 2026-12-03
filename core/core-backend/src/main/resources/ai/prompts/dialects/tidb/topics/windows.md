# 排名、环比、分桶、移动窗口与累计额

> 保留明细行后做并列排名、逐笔累计金额、比较相邻行或计算分组中首末值时读。

TiDB 8.5 的窗口需要 tidb_enable_window_function 开启。使用 `fn(...) OVER ([PARTITION BY ...] [ORDER BY ...] [frame])`，或从 `WINDOW w AS (...)` 引用 `OVER w`。窗口结果需外层 SELECT 过滤，输出行顺序仍由最外层 ORDER BY 指定。

- `ROW_NUMBER()` 给行编号；`RANK()` 并列同名次且跳号；`DENSE_RANK()` 并列同名次且连续。均从 1 起。ROW_NUMBER 需追加唯一键保持稳定；若并列业务值应同排名，RANK 的排序只用参与排名的业务值。
- `CUME_DIST()` 是截至当前同值组的累计行数除以分区总数。`PERCENT_RANK()` 是 (RANK−1)/(行数−1)，单行得 0。`NTILE(n)` 把有序分区尽量等分为 n 个桶，返回从 1 起的桶号。
- `LAG(x[,n[,default]])`、`LEAD(x[,n[,default]])` 返回相隔 n 行的前/后值。n 默认 1，超出分区时默认 NULL；被取行中 x 为 NULL 就返回 NULL。`FIRST_VALUE(x)`、`LAST_VALUE(x)`、`NTH_VALUE(x,n)` 返回当前帧的首、末、第 n（从 1 起）项，越界 NULL。
- ROWS 按物理行定边，RANGE 按排序键的值及并列组定边。常用边界为 UNBOUNDED PRECEDING、n PRECEDING、CURRENT ROW、n FOLLOWING、UNBOUNDED FOLLOWING。带 ORDER BY 时默认帧截至当前同值组；求整组末值用 ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING。SUM、COUNT、AVG 等支持 OVER，按分区的去重计数用单独分组查询。

~~~sql
WITH sales AS (SELECT 1 id,10 amount UNION ALL SELECT 2,10 UNION ALL SELECT 3,25)
SELECT id, RANK() OVER (ORDER BY amount) AS r,
       SUM(amount) OVER (ORDER BY id ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW) AS running,
       LAG(amount) OVER (ORDER BY id) AS previous_amount FROM sales ORDER BY id
~~~

三行的名次为 1、1、3，累计额为 10、20、45，前一笔为 NULL、10、10。计算字段能录入的函数和聚合受编辑器表达式规则约束；完整窗口查询在 SQL 编辑器执行。

8.5.8 的执行计划检查只接受默认的 RESPECT NULLS 和 FROM FIRST。IGNORE NULLS、FROM LAST、GROUPS 帧以及 DISTINCT 窗口均会被拒绝。使用日期排序的 RANGE 间隔帧时，须用单个相容排序键；整组末值用完整帧。
