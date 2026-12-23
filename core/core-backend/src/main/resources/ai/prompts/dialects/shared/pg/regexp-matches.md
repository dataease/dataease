REGEXP_MATCHES 返回文本数组的集合。g 标志取所有匹配，例如 `SELECT * FROM regexp_matches('a1a2','a[0-9]', 'g')` 返回两行。无匹配时返回零行。
在数据集 SQL 中展开集合。需要保持原行数的计算字段标量公式不能直接使用这个函数。
