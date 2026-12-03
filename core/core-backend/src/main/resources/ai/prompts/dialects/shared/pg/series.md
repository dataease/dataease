在数据集 SQL 的 FROM 中展开 generate_series 返回的行集，计算字段标量公式作用于已有画布字段。
数值步长默认为 1。`SELECT * FROM generate_series(3,9,3)` 返回 3、6、9。步长恰好抵达终点时包含终点。任一参数为 NULL 或步长方向与起止值相反时返回零行，步长为零会报错。
