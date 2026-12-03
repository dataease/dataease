# 摘要、校验、压缩与字节转换

> 核对字节摘要、辨别十六进制文本和原始字节或计算压缩前的长度时读。

{{shared:mysql/hashes-compression}}

- SM3(s) 返回 64 位十六进制文本。
- `AES_ENCRYPT(data,key[,iv])`、`AES_DECRYPT(ciphertext,key[,iv])` 取决于实例 block_encryption_mode，要求 IV 的模式必须提供 IV。结果为二进制；此基线不接收 MySQL 8.0.30 新增的 KDF 参数。旧数据的 ENCODE(s,key)、DECODE(bytes,key) 是两参数旧格式转换，PASSWORD(s) 返回旧认证散列，均不适合作为业务身份字段。VALIDATE_PASSWORD_STRENGTH(s) 在对应密码验证配置下返回强度评分。
- 8.5.8 虽注册了 DES_ENCRYPT、DES_DECRYPT、ENCRYPT、OLD_PASSWORD 的兼容名称，构造函数会报未实现。STATEMENT_DIGEST、STATEMENT_DIGEST_TEXT 与 MySQL Enterprise 专属加密组件不属于此基线。
