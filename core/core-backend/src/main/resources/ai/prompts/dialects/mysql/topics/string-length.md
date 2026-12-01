# 文本字符数与字节数

> 统计字符数、字节数或查询 CHAR_LENGTH、CHARACTER_LENGTH、LENGTH、OCTET_LENGTH 时读。

`CHAR_LENGTH(str)` 按字符编码的码点计数，别名为 `CHARACTER_LENGTH(str)`。
`LENGTH(str)` 按字节计数，别名为 `OCTET_LENGTH(str)`。输入为 NULL 时都返回 NULL。

例如，在 utf8mb4 连接中，`SELECT CHAR_LENGTH('订单'), LENGTH('订单')` 返回 2 和 6。

`BIT_LENGTH(str)` 返回同一字符串的位数。utf8mb4 下 `BIT_LENGTH('月')` 为 24。

MySQL 8.0.46 · 2026-12-01。
[MySQL 8.0 字符串函数](https://dev.mysql.com/doc/refman/8.0/en/string-functions.html#function_char-length)
