# 排名与分布 · RANK 至 CUME_DIST

> 比较并列名次、密集排名或累计分布时读。RANK、DENSE_RANK、PERCENT_RANK、CUME_DIST。

窗口保留原行数。窗口内排序决定计算次序，最终展示顺序由查询最外层 ORDER BY 决定。

## RANK

`RANK() OVER windowNameOrSpecification`

并列同名次，下一名跳号。

示例 `SELECT RANK() OVER (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `BIGINT`，`1 / 2 / 3`。

## DENSE_RANK

`DENSE_RANK() OVER windowNameOrSpecification`

并列同名次，下一名连续。

示例 `SELECT DENSE_RANK() OVER (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `BIGINT`，`1 / 2 / 3`。

## PERCENT_RANK

`PERCENT_RANK() OVER windowNameOrSpecification`

将名次映射到 0 至 1 的比例。

示例 `SELECT PERCENT_RANK() OVER (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`0.0 / 0.5 / 1.0`。

## CUME_DIST

`CUME_DIST() OVER windowNameOrSpecification`

返回当前行及其同值组之前与之相等的行所占比例。

示例 `SELECT CUME_DIST() OVER (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`0.3333333333333333 / 0.6666666666666666 / 1.0`。
