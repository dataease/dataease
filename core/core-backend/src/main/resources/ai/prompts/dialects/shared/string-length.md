# 文本字符数与字节数

> 查字符长度、字符数、字符串字节长度或位数：CHAR_LENGTH、CHARACTER_LENGTH、OCTET_LENGTH、BIT_LENGTH。

{{shared:mysql/string-length}}

上例可在 utf8mb4 连接中执行，字符数按码点计算。`OCTET_LENGTH(str)` 是 LENGTH 的别名。
`BIT_LENGTH(str)` 返回位数。utf8mb4 下 `BIT_LENGTH('月')` 为 24。以上函数输入 NULL 时都返回 NULL。
