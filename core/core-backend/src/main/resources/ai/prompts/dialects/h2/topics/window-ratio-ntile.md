# 分桶与占比 · NTILE 至 RATIO_TO_REPORT

> 需要分桶与占比的签名、输入条件或返回值时读。NTILE、RATIO_TO_REPORT。

窗口保留原行数。窗口内排序决定计算次序，最终展示顺序由查询最外层 ORDER BY 决定。

## NTILE

`NTILE(long) OVER windowNameOrSpecification`

将有序分区尽量等分为 N 桶，返回从一开始的桶号。

示例 `SELECT NTILE(2) OVER (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `BIGINT`，`1 / 1 / 2`。

## RATIO_TO_REPORT

`RATIO_TO_REPORT(value) OVER windowNameOrSpecification`

以当前值除以分区总和，分母为零返回 NULL，窗口只指定分区。

示例 `SELECT RATIO_TO_REPORT(y) OVER () FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `DOUBLE PRECISION`，`0.19047619047619047 / 0.3333333333333333 / 0.47619047619047616`。
