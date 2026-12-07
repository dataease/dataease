CHAR_LENGTH 按字符计数，OCTET_LENGTH 按编码后的字节计数。
UTF-8 下，`SELECT CHAR_LENGTH('沪A'), OCTET_LENGTH('沪A')` 分别得到 2 个字符和 4 个字节。两个函数对 SQL NULL 文本都返回 NULL。
