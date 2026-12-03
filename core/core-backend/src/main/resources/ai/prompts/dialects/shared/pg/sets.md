集合运算按列位置对齐，分支应有相同列数和可归并的类型。`SELECT 1 UNION ALL SELECT 1` 保留两行，改用 UNION 会合并并去重，只留一行。INTERSECT 取交集，EXCEPT 取差集。
多个操作混用时以括号明确顺序。对合并后的结果统一排序或分页，把 ORDER BY 和 LIMIT 放在最外层。
