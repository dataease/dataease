# JDBC 转义函数：上下文

> 查询 JDBC 花括号写法、核对 上下文 转义名、参数或返回类型时读。

在 DataEase Calcite 1.35.40-de 直接执行以下表达式。JDBC 转义以花括号包住 fn 和调用。示例按单行常量求值，数据库身份、
当前时间以及随机值依运行环境而变。

- `{fn DATABASE()}`。例 `{fn DATABASE()}` → `随环境或求值时刻而变`（VARCHAR）。
- `{fn IFNULL(value1, value2)}`。例 `{fn IFNULL(CAST(NULL AS INTEGER), 2)}` →
  `2`（INTEGER）。
- `{fn USER()}`。例 `{fn USER()}` → `随环境或求值时刻而变`（VARCHAR）。

[Apache Calcite 1.35.0 JDBC 转义参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#jdbc-function-escape)
。核对日期 2026-12-01。
