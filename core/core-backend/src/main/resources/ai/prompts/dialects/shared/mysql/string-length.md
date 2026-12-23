`CHAR_LENGTH(str)` 按字符计数，别名为 `CHARACTER_LENGTH(str)`。`LENGTH(str)` 按字节计数。
多字节文本的字符数可能小于字节数。以 UTF-8 文本为例，`SELECT CHAR_LENGTH('订单'), LENGTH('订单')` 返回 2 和 6。
