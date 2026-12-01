# 摘要、校验、压缩与字节转换

> 核对字节摘要、辨别十六进制文本和原始字节或计算压缩前的长度时读。

- `MD5(s)` 返回 32 位十六进制文本。SHA(s) 与 SHA1(s) 返回 40 位十六进制文本；SHA2(s,bits) 支持位数 224、256、384、512，0 等同 256。SM3(s) 返回 64 位十六进制文本。CRC32(s) 是整数校验值。比较摘要前统一空值、编码和拼接方式。
- `COMPRESS(bytes)` 返回压缩的二进制串；`UNCOMPRESS(compressed)` 恢复原字节，`UNCOMPRESSED_LENGTH(compressed)` 返回原字节数。展示时可先 HEX。RANDOM_BYTES(n) 返回 1 至 1024 个随机字节，输出会变化。
- `AES_ENCRYPT(data,key[,iv])`、`AES_DECRYPT(ciphertext,key[,iv])` 取决于实例 block_encryption_mode，要求 IV 的模式必须提供 IV。结果为二进制；此基线不接收 MySQL 8.0.30 新增的 KDF 参数。旧数据的 ENCODE(s,key)、DECODE(bytes,key) 是两参数旧格式转换，PASSWORD(s) 返回旧认证散列，均不适合作为业务身份字段。VALIDATE_PASSWORD_STRENGTH(s) 在对应密码验证配置下返回强度评分。
- 8.5.8 虽注册了 DES_ENCRYPT、DES_DECRYPT、ENCRYPT、OLD_PASSWORD 的兼容名称，构造函数会报未实现。STATEMENT_DIGEST、STATEMENT_DIGEST_TEXT 与 MySQL Enterprise 专属加密组件不属于此基线。

~~~sql
SELECT CHAR_LENGTH(SHA2('sample',256)), UNCOMPRESSED_LENGTH(COMPRESS('ABCD')),
       HEX(UNCOMPRESS(COMPRESS('ABCD')))
~~~

应得到 64、4、'41424344'。这些例子只使用公开常量。
