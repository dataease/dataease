# crytographic functions · aes_decrypt 至 to_base64

> 在 StarRocks 3.5 查询 crytographic functions 的参数、写法或返回值时读。

### aes_decrypt

`AES_DECRYPT(ciphertext, key_str)`

用 AES_128_ECB 和相同的密钥解密，返回 VARCHAR 表示的明文字节，输入无效时返回 NULL。

示例 `SELECT AES_DECRYPT(AES_ENCRYPT('demo', 'sample-key'), 'sample-key')`

### aes_encrypt

`aes_encrypt(str,key_str)`

使用 AES_128_ECB 算法对字符串 `str` 进行加密并返回一个二进制字符串。

### base64_decode_binary

`base64_decode_binary(str)`

解码某个 Base64 编码的字符串，并返回一个 VARBINARY 类型的值。

示例 `select hex(base64_decode_binary(to_base64("Hello StarRocks")))`

### base64_decode_string

`base64_decode_string(str)`

同 from_base64() 函数，用于解码某个 Base64 编码的字符串，是 to_base64() 函数的反向函数。

示例 `select base64_decode_string(to_base64("Hello StarRocks"))`

### from_base64

`from_base64(str)`

将 Base64 编码过的字符串 `str` 进行解码。反向函数为 to_base64。

示例 `select from_base64("starrocks")`

### md5

`md5(expr)`

使用 MD5 加密算法将给定字符串进行加密，输出一个 128-bit 的校验和 (checksum)。校验和以 32 字符的十六进制字符串表示。

示例 `select md5('abc')`

### md5sum

`md5sum(expr,...)`

计算多个输入参数的 MD5 128-bit 校验和 (checksum)，以 32 字符的十六进制字符串表示。该函数可接收多个参数，与 md5() 函数相比，文件检查的效率更高。如果传入单个参数，md5sum 和 md5 计算结果相同。

示例 `select md5sum("starrocks")`

### md5sum_numeric

`LARGEINT md5sum_numeric(VARCHAR expr,...)`

计算多个输入参数的 MD5 128-bit 校验和 (checksum), 返回 MD5 值的十进制表示。

示例 `select md5sum_numeric("starrocks")`

### sha2

`VARCHAR sha2(VARCHAR expr, INT hash_length)`

计算 SHA-2 系列哈希函数 (SHA-224/SHA-256/SHA-384/SHA-512)。

示例 `select sha2('abc',224)`

### sm3

`SM3(str)`

使用 SM3 摘要算法，将字符串 `str` 加密为 256-bit 的 十六进制字符串，每 32 位用空格分隔。

示例 `select sm3('l')`

### to_base64

`to_base64(str)`

将字符串 `str` 进行 Base64 编码。反向函数为 from_base64。

示例 `select to_base64("starrocks")`
