# Encryption Functions · AES_DECRYPT 至 UNCOMPRESS

> 在 MariaDB 13.0.2 查 Encryption Functions 的参数、写法或返回结果时读。

### AES_DECRYPT

`AES_DECRYPT(crypt_str,key_str)`

该示例返回 `C57C4B`。

示例 `SELECT HEX(AES_ENCRYPT('foo', 'bar', '0123456789abcdef', 'aes-128-ctr')) AS x`

### AES_ENCRYPT

`AES_ENCRYPT(str,key_str)`

该示例返回 `42A3EB91E6DFC40A900D278F99E0726E`。

示例 `SELECT HEX(AES_ENCRYPT('foo', 'bar', '0123456789abcdef', 'aes-256-cbc')) AS x`

### COMPRESS

`COMPRESS(string_to_compress)`

该示例返回 `21`。

示例 `SELECT LENGTH(COMPRESS(REPEAT('a',1000)))`

### DECODE

`DECODE(crypt_str,pass_str)`

该示例返回 `found1`。

示例 `SELECT DECODE_ORACLE(2+1,3*1,'found1',3*2,'found2','default')`

### DECODE_ORACLE

DECODE_ORACLE(value, search1, result1[, search2, result2]...[, default]) 按顺序比较值。Oracle 兼容变体允许两个 NULL 匹配。

### DES_DECRYPT

`DES_DECRYPT(crypt_str[,key_str])`

### DES_ENCRYPT

`DES_ENCRYPT(str[,{key_num|key_str}])`

示例 `SELECT customer_address FROM customer_table WHERE crypted_credit_card = DES_ENCRYPT('credit_card_number')`

### ENCODE

`ENCODE(str,pass_str)`

### ENCRYPT

`ENCRYPT(str[,salt])`

该示例返回 `4I5BsEx0lqTDk`。

示例 `SELECT ENCRYPT('encrypt me')`

### KDF

`KDF(key_str, salt [, {info | iterations} [, kdf_name [, width ]]])`

该示例返回 `612875F859CFB4EE0DFEFF9F2A18E836`。

示例 `select hex(kdf('foo', 'bar', 'infa', 'hkdf'))`

### MD5

`MD5(str)`

该示例返回 `ae2b1fca515949e5d54fb22b8ed95575`。

示例 `SELECT MD5('testing')`

### SHA1

`SHA1(str), SHA(str)`

该示例返回 `af969fc2085b1bb6d31e517d5c456def5cdd7093`。

示例 `SELECT SHA1('some boring text')`

### SHA2

`SHA2(str,hash_len)`

该示例返回 `6cc67add32286412efcab9d0e1675a43a5c2ef3cec8879f81516ff83`。

示例 `SELECT SHA2('Maria',224)`

### UNCOMPRESS

`UNCOMPRESS(string_to_uncompress)`

该示例返回 `a string`。

示例 `SELECT UNCOMPRESS(COMPRESS('a string'))`
