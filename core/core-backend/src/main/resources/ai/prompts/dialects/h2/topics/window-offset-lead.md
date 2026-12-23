# 前后行比较 · LEAD 至 LAG

> 比较前一行、后一行及其差额时读。LEAD、LAG。

窗口保留原行数。窗口内排序决定计算次序，最终展示顺序由查询最外层 ORDER BY 决定。

## LEAD

`LEAD(value [, offsetInt [, defaultValue]]) [{RESPECT|IGNORE} NULLS] OVER windowNameOrSpecification`

取本分区后续指定偏移行的值，越界时返回默认值。

示例 `SELECT LEAD(y,1,0) OVER (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`7 / 10 / 0`。

## LAG

`LAG(value [, offsetInt [, defaultValue]]) [{RESPECT|IGNORE} NULLS] OVER windowNameOrSpecification`

取本分区前面指定偏移行的值，越界时返回默认值。

示例 `SELECT LAG(y,1,0) OVER (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`0 / 4 / 7`。
