# JDBC 转义函数：上下文

> 查询 JDBC 花括号写法、核对 上下文 转义名、参数或返回类型时读。

JDBC 转义写作 `{fn 函数名(参数)}`。

- `{fn DATABASE()}`。例 `{fn DATABASE()}` → `随环境或求值时刻而变`（VARCHAR）。
- `{fn IFNULL(value1, value2)}`。例 `{fn IFNULL(CAST(NULL AS INTEGER), 2)}` →
  `2`（INTEGER）。
- `{fn USER()}`。例 `{fn USER()}` → `随环境或求值时刻而变`（VARCHAR）。
