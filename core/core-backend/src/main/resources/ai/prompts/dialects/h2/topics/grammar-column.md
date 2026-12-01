# 查询表达式与运算符 · Column

> 需要查询表达式与运算符的签名、输入条件或返回值时读。Column。

## Column

`[[schemaName.]tableAlias.] { columnName | { _ROWID_ } }`

用表别名限定列以消除连接中的歧义，使用实际元数据提供的物理列。

示例 `SELECT t.x FROM (VALUES (9)) t(x)`。本例返回 `INTEGER`，`9`。
