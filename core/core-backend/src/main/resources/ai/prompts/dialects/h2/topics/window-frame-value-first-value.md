# 窗口首尾与第 N 个值 · FIRST_VALUE 至 NTH_VALUE

> 需要窗口首尾与第 N 个值的签名、输入条件或返回值时读。FIRST_VALUE、LAST_VALUE、NTH_VALUE。

窗口保留原行数。窗口内排序决定计算次序，最终展示顺序由查询最外层 ORDER BY 决定。

## FIRST_VALUE

`FIRST_VALUE(value) [{RESPECT|IGNORE} NULLS] OVER windowNameOrSpecification`

从明确的整分区帧取第一个值，可指定忽略 NULL。

示例 `SELECT FIRST_VALUE(y) OVER (ORDER BY x ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`4 / 4 / 4`。

## LAST_VALUE

`LAST_VALUE(value) [{RESPECT|IGNORE} NULLS] OVER windowNameOrSpecification`

从明确的整分区帧取最后一个值，可指定忽略 NULL。

示例 `SELECT LAST_VALUE(y) OVER (ORDER BY x ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`10 / 10 / 10`。

## NTH_VALUE

`NTH_VALUE(value, nInt) [FROM {FIRST|LAST}] [{RESPECT|IGNORE} NULLS] OVER windowNameOrSpecification`

从明确的整分区帧取第 N个值，可指定忽略 NULL。

示例 `SELECT NTH_VALUE(y,2) OVER (ORDER BY x ROWS BETWEEN UNBOUNDED PRECEDING AND UNBOUNDED FOLLOWING) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER`，`7 / 7 / 7`。
