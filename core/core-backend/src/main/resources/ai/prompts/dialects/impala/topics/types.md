# Impala 标量类型、字面量与类型转换

> 确定整数精度、DECIMAL、字符串、二进制或日期类型，或按模式转换日期文本时读。

`TINYINT`、`SMALLINT`、`INT / INTEGER`、`BIGINT` 为有符号的 1、2、4、8 字节整数。`FLOAT`、`DOUBLE / REAL` 为近似数。`DECIMAL(p,s)` 保存定点金额，精度最高 38，小数位数在 0 到 p 之间。`BOOLEAN` 保存 TRUE 或 FALSE，SQL NULL 表示未知。

`STRING` 可变长，`CHAR(n)` 固定长度（n 最大 255），`VARCHAR(n)` 可变长且有上限（n 最大 65535）。`BINARY` 表示原始字节，支持的函数比 STRING 少，比如 LENGTH、CONCAT、COUNT。展示二进制前选择合适的文本编码。`DATE` 从 0001-01-01 到 9999-12-31，`TIMESTAMP` 从 1400-01-01 到 9999-12-31，时间值本身不保存时区。ARRAY、MAP、STRUCT 的路径和展开见集合专题。

用 `DATE '2024-02-29'`、`CAST('2025-01-01 08:00:00' AS TIMESTAMP)`、`TRUE`、`NULL`、整数、小数和引号字符串写字面值。`CAST(expr AS type)` 明确类型。`CAST('31/01/2025' AS DATE FORMAT 'DD/MM/YYYY')` 按 SQL 格式模型读为 2025-01-31。转向字符串时可用 `CAST(d AS STRING FORMAT 'YYYY-MM-DD')`。FORMAT 模式与 FROM_TIMESTAMP 使用的模式不同，例如前者分钟用 MI。数值或时间转换须核对范围。部分无效转换产生 NULL，部分类型转换会报错。`TYPEOF(expr)` 返回实际推断类型。
