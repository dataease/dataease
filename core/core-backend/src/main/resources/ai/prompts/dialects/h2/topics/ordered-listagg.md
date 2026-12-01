# 按序合并文本与数组 · LISTAGG 至 ARRAY_AGG

> 需要按序合并文本与数组的签名、输入条件或返回值时读。LISTAGG、ARRAY_AGG。

聚合在当前组内计算。FILTER (WHERE 条件) 先限制参与行，OVER 可按分区或窗口帧计算。

## LISTAGG

`LISTAGG ( [ DISTINCT|ALL ] string [, separatorString] [ ON OVERFLOW { ERROR | TRUNCATE [ filterString ] { WITH | WITHOUT } COUNT } ] ) withinGroupSpecification [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

按组内排序后拼接非空值，可指定分隔符与结果溢出策略。

示例 `SELECT LISTAGG(x, '/') WITHIN GROUP (ORDER BY x DESC) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `CHARACTER VARYING`，`3/2/1`。

## ARRAY_AGG

`ARRAY_AGG ( [ DISTINCT|ALL ] value [ ORDER BY sortSpecificationList ] ) [FILTER (WHERE expression)] [OVER windowNameOrSpecification]`

按指定顺序将值收集为同类型的数组，参与排序的键可与值不同。

示例 `SELECT ARRAY_AGG(y ORDER BY x DESC) FROM (VALUES (1, 4), (2, 7), (3, 10)) t(x,y)`。本例返回 `INTEGER ARRAY`，`[10, 7, 4]`。
