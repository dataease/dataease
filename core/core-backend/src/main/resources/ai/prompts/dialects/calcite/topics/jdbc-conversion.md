# JDBC 转义函数：类型转换

> 查询 JDBC 花括号写法、核对 类型转换 转义名、参数或返回类型时读。

在 DataEase Calcite 1.35.40-de 直接执行以下表达式。JDBC 转义以花括号包住 fn 和调用。示例按单行常量求值，数据库身份、
当前时间以及随机值依运行环境而变。

- `{fn CONVERT(value, type)}`。例 `{fn CONVERT('2', SQL_INTEGER)}` → `2`（INTEGER）。

[Apache Calcite 1.35.0 JDBC 转义参考](https://github.com/apache/calcite/blob/calcite-1.35.0/site/_docs/reference.md#jdbc-function-escape)
。核对日期 2026-12-01。
