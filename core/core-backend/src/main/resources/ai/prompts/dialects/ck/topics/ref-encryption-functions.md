# encryption-functions · HMAC 至 tryDecrypt

> 在 ClickHouse 查 encryption-functions 的参数、写法或返回结果时读。

### HMAC

`HMAC(mode, message, key)`

适用于 25.12.0 起。返回一个包含 HMAC 摘要的二进制字符串。String

示例 `SELECT hex(HMAC('sha256', 'The quick brown fox jumps over the lazy dog', 'secret_key'))`

### aes_decrypt_mysql

`aes_decrypt_mysql(mode, ciphertext, key[, iv])`

返回解密后的字符串。String

示例 `SELECT aes_decrypt_mysql('aes-256-ofb', unhex('24E9E4966469'), '123456789101213141516171819202122', 'iviviviviviviviv123456') AS plaintext`

### aes_encrypt_mysql

`aes_encrypt_mysql(mode, plaintext, key[, iv])`

适用于 20.12.0 起。密文 (二进制字符串) 。String

示例 `SELECT encrypt('aes-256-ofb', 'Secret', '12345678910121314151617181920212', 'iviviviviviviviv') = aes_encrypt_mysql('aes-256-ofb', 'Secret', '12345678910121314151617181920212', 'iviviviviviviviv') AS ciphertexts_equal`

### decrypt

`decrypt(mode, ciphertext, key[, iv, aad])`

返回解密后的明文。String

示例 `SELECT comment, hex(secret) FROM encryption_test`

### encrypt

`encrypt(mode, plaintext, key[, iv, aad])`

返回二进制字符串形式的密文。String

示例 `SELECT comment, hex(secret) FROM encryption_test`

### tryDecrypt

`tryDecrypt(mode, ciphertext, key[, iv, aad])`

返回解密后的 String，如果解密失败则返回 NULL。Nullable(String)
