# 行编号 · ROW_NUMBER

> 需要行编号的签名、输入条件或返回值时读。ROW_NUMBER。

窗口保留原行数。窗口内排序决定计算次序，最终展示顺序由查询最外层 ORDER BY 决定。

## ROW_NUMBER

`ROW_NUMBER() OVER windowNameOrSpecification`

逐行编号，需唯一排序键确保稳定。

示例 `SELECT ROW_NUMBER() OVER (ORDER BY x) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `BIGINT`，`1 / 2 / 3`。
