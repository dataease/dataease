# GaussDB 字段摘要与加解密

> 对业务标识计算十六进制摘要，或按现有字段的加密格式转换值时读。

`gs_digest('order-17','sha256')` 返回十六进制 text。算法可选 SHA256、SHA384、SHA512、SM3，原文不能为 NULL。

### aes_decrypt

- `aes_decrypt(pass_str, key_str, init_vector)` → text。仅 sql_compatibility='B' 时可用。

### aes_encrypt

- `aes_encrypt(str, key_str, init_vector)` → text。仅 sql_compatibility='B' 时可用。

### gs_decrypt

- `gs_decrypt(decryptstr, keystr, decrypttype)` → text。

### gs_decrypt_aes128

- `gs_decrypt_aes128(decryptstr,keystr)` → text。

### gs_decrypt_bytea

- `gs_decrypt_bytea(decryptstr, keystr, decrypttype)` → text。

### gs_digest

- `gs_digest(input_string, hash_algorithm)` → text。

### gs_encrypt

- `gs_encrypt(encryptstr,keystr, encrypttype)` → text。

### gs_encrypt_aes128

- `gs_encrypt_aes128(encryptstr,keystr)` → text。

### gs_encrypt_bytea

- `gs_encrypt_bytea(encryptstr, keystr, encrypttype)` → bytea。

[华为云 GaussDB 集中式 V2.0-8.x · 安全函数](https://support.huaweicloud.com/centralized-devg-v8-gaussdb/gaussdb-42-2047.html)
