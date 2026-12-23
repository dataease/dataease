# JDBC 转义函数：类型转换

> 查询 JDBC 花括号写法、核对 类型转换 转义名、参数或返回类型时读。

JDBC 转义写作 `{fn 函数名(参数)}`。

- `{fn CONVERT(value, type)}`。例 `{fn CONVERT('2', SQL_INTEGER)}` → `2`（INTEGER）。
