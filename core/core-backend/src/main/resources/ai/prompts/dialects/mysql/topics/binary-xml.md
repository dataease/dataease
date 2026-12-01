# 散列、压缩、加密与 XML

> 求摘要或压缩长度、解析 XPath，或需确认密码与加密组件的运行条件时读。

- `MD5(s)`、`SHA1(s)`（别名 `SHA(s)`）、`SHA2(s,bits)` 返回十六进制摘要文本。SHA2 的 bits 支持 224、
  256、384、512 或 0（同 256）。`CHAR_LENGTH(SHA2('sample',256))` 为 64。MD5/SHA1
  可用于历史格式核对。`RANDOM_BYTES(n)` 返回 n 个随机字节，n 为 1–1024，如 `LENGTH(RANDOM_BYTES(8))`
  为 8。
- `AES_ENCRYPT(plaintext,key[,iv][,kdf[,salt[,info_or_iterations]]])` 与
  `AES_DECRYPT(ciphertext,key,...)` 返回二进制密文或还原字节，模式取决于 block_encryption_mode。需要
  IV 的模式至少 16 字节。自 8.0.30 可选 hkdf 的 info、pbkdf2_hmac 的 iterations，受 OpenSSL
  版本支持限制。解密需要同一算法、模式、参数。用已授权测试参数作 `AES_DECRYPT(AES_ENCRYPT(s,k),k)` 可检验默认 ECB
  形式的往返。查询只绑定获准的测试参数，避开业务密钥。`VALIDATE_PASSWORD_STRENGTH(s)` 返回策略评分（0–100），实际评分依赖
  validate_password 组件/旧插件。在没有相应支持时返回 0。例 `VALIDATE_PASSWORD_STRENGTH('demo')`
  评估样例文本。
- `COMPRESS(s)` 返回压缩字节，`UNCOMPRESS(blob)` 还原字节，`UNCOMPRESSED_LENGTH(blob)` 返回原字节数。
  `UNCOMPRESSED_LENGTH(COMPRESS('abc'))` 为 3。前提是服务端有 zlib。
- `STATEMENT_DIGEST(sql_text)` 返回归一化 SQL 的摘要，`STATEMENT_DIGEST_TEXT(sql_text)`
  返回归一化文本。两者解析传入的 SQL，`STATEMENT_DIGEST_TEXT('SELECT 3')` 产生隐藏常量的语句模板。结果受版本及
  max_digest_length 等配置限制。
- `ExtractValue(xml,xpath)` 返回匹配节点首个文本子节点的文本，多个节点用空格分隔，无匹配可为空串。
  `ExtractValue('<r><q>4</q></r>','/r/q')` 得 '4'。
  `UpdateXML(xml,xpath,replacement)` 返回替换了唯一匹配节点的 XML 字符串，匹配数非 1 则保留原文。
  `UpdateXML('<r><q>1</q></r>','/r/q','<q>2</q>')` 得 `<r><q>2</q></r>`。实现仅支持
  XPath 1.0 的子集。

MySQL 8.0.46 · 2026-12-01。
[encryption-functions](https://dev.mysql.com/doc/refman/8.0/en/encryption-functions.html)
[xml-functions](https://dev.mysql.com/doc/refman/8.0/en/xml-functions.html)
