# Impala 哈希摘要与 AES

> 在 Apache Impala 4.5.0 计算散列、加密字节或按 AES 模式还原明文时读。

## FNV_HASH

计算 FNV 哈希。相同字面值的不同数值类型可能产生不同结果。

`(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(DATE)` / `(STRING)` / `(TIMESTAMP)` / `(DECIMAL)` → `BIGINT`

示例 `FNV_HASH(42)`

## MURMUR_HASH

计算 Murmur 哈希。

`(TINYINT)` / `(SMALLINT)` / `(INT)` / `(BIGINT)` / `(FLOAT)` / `(DOUBLE)` / `(DATE)` / `(STRING)` / `(BINARY)` / `(TIMESTAMP)` / `(DECIMAL)` → `BIGINT`

示例 `MURMUR_HASH('hello')`

## SHA1

生成 SHA-1 摘要文本。

`(STRING)` → `STRING`

示例 `SHA1('hello')`

## SHA2

第二参指定 SHA-2 位数，返回十六进制摘要。

`(STRING, INT)` → `STRING`

示例 `SHA2('hello', 256)`

## MD5

生成 MD5 摘要文本。

`(STRING)` → `STRING`

示例 `MD5('hello')`

## AES_ENCRYPT

按指定 AES 模式、密钥和初始化向量加密，返回二进制内容的 STRING。按模式核对密钥和 IV 长度。

`(STRING, STRING, STRING, STRING)` → `STRING`

示例 `AES_ENCRYPT('data', '0123456789abcdef', 'AES_128_ECB', '')`

## AES_DECRYPT

用与加密相同的模式、密钥和 IV 从密文字节恢复明文。

`(STRING, STRING, STRING, STRING)` → `STRING`

示例 `AES_DECRYPT(ciphertext, key_bytes, mode_name, iv_bytes)`
