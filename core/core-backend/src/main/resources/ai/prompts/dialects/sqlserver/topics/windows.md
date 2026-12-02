# 窗口顺序、排名与累计区间

> 计算累计额、同比、首末值、名次、移动平均、命名窗口时读。

OVER (PARTITION BY ... ORDER BY ...) 保留每条明细。需要逐行累计时显式指定 ROWS BETWEEN UNBOUNDED PRECEDING AND CURRENT ROW，并用唯一排序尾键消除并列。可指定框架的函数在有排序而未写框架时默认 RANGE ... CURRENT ROW。同一排序值的行落在同一边界。
取整个分区末值用 `LAST_VALUE(v) OVER (PARTITION BY k ORDER BY id ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING)`。排序方向决定 LAG/LEAD 的前后。2022 起支持部分分析函数的 IGNORE NULLS，LAG/LEAD 相关修复在 2022 CU4。
兼容级别 160 支持命名窗口 `WINDOW w AS (PARTITION BY k ORDER BY id)`，在 SELECT 中写 `ROW_NUMBER() OVER w`。以派生表或 CTE 包住窗口列再筛选。

    SELECT id, SUM(v) OVER (ORDER BY id ROWS BETWEEN 1 PRECEDING AND CURRENT ROW) AS rolling
    FROM (VALUES (1,5),(2,9),(3,2)) AS x(id,v)

id 为 1、2、3 的行对应的 rolling 分别是 5、14、11。
