generate_subscripts 列出指定维度的真实下标，适用于下界不为 1 的数组。空数组返回零行。第三个参数为 true 时倒序列出。
例如 `SELECT * FROM generate_subscripts(ARRAY[3,6],1)` 返回 1、2，`SELECT * FROM generate_subscripts(ARRAY[5,8],1,true)` 返回 2、1。
