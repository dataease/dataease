# 文本字符数与字节数

> 查字符长度、字符数、字符串字节长度或位数：CHAR_LENGTH、CHARACTER_LENGTH、OCTET_LENGTH、BIT_LENGTH。

`CHAR_LENGTH(str)` 按字符编码的码点计数，别名为 `CHARACTER_LENGTH(str)`。
`LENGTH(str)` 按字节计数，别名为 `OCTET_LENGTH(str)`。输入为 NULL 时都返回 NULL。

例如，在 utf8mb4 连接中，`SELECT CHAR_LENGTH('订单'), LENGTH('订单')` 返回 2 和 6。

`BIT_LENGTH(str)` 返回同一字符串的位数。utf8mb4 下 `BIT_LENGTH('月')` 为 24。
