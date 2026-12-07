按组拼接非空字符串时优先用 `STRING_AGG(item, ',' ORDER BY item)`。NULL 输入不参与拼接。也可按另一列排序，如 `string_agg(x, ',' ORDER BY id)`。聚合内部的 ORDER BY 决定组内拼接顺序，外层 ORDER BY 只排列结果行。例如输入 B、NULL、A，按字母升序拼接得到 A,B。
