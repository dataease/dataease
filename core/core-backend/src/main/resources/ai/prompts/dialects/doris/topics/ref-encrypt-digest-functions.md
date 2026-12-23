# encrypt digest functions · AES_DECRYPT 至 XXHASH_64

> 在 Apache Doris 3.x 查询 encrypt digest functions 的参数、写法或返回值时读。

### AES_DECRYPT

`AES_DECRYPT(ciphertext, key_str [, init_vector] [, encryption_mode])`

使用与加密时相同的密钥、模式和初始化向量解密。成功返回明文字节，失败返回 NULL。3.0.2 及以前的双参数调用固定使用 AES_128_ECB，3.0.3 起遵循会话模式。

示例 `SELECT AES_DECRYPT(AES_ENCRYPT('demo', 'sample-key', '', 'AES_128_ECB'), 'sample-key', '', 'AES_128_ECB')`

### AES_ENCRYPT

`AES_ENCRYPT( <str>, <key_str>[, <init_vector>][, <encryption_mode>])`

AES 加密函数。该函数与 MySQL 中的 `AES_ENCRYPT` 函数行为一致。默认采用 `AES_128_ECB` 算法，padding 模式为 `PKCS7`。

### CRC32

`CRC32( <str> )`

使用 CRC32 算法计算结果。

示例 `select crc32("abc"),crc32("中国")`

### MD5

`MD5( <str> )`

计算 MD5 128-bit

示例 `select md5("abc")`

### MD5SUM

`MD5SUM( <str> [ , <str> ... ] )`

计算 多个字符串 MD5 128-bit

示例 `select md5("abcd"),md5sum("ab","cd")`

### MURMUR_HASH3_32

`MURMUR_HASH3_32( <str> [ , <str> ... ] )`

计算 32 位 murmur3 hash 值

示例 `select murmur_hash3_32(null), murmur_hash3_32("hello"), murmur_hash3_32("hello", "world")`

### MURMUR_HASH3_64

`MURMUR_HASH3_64( <str> [ , <str> ... ] )`

计算 64 位 murmur3 hash 值

示例 `select murmur_hash3_64(null), murmur_hash3_64("hello"), murmur_hash3_64("hello", "world")`

### MURMUR_HASH3_64_V2

`MURMUR_HASH3_64_V2(str [, str ...])`

计算 MurmurHash3 128 位结果的第一个 64 位分量，得到有符号整数。任一参数为 NULL 时返回 NULL。

示例 `SELECT MURMUR_HASH3_64_V2('hello')`

### SHA1

`SHA1( <str> )`

使用 SHA1 算法对信息进行摘要处理。

示例 `select sha("123"), sha1("123")`

### SHA2

`SHA2( <str>, <digest_length>)`

使用 SHA2 对信息进行摘要处理。

示例 `select sha2('abc', 224), sha2('abc', 384), sha2(NULL, 512)`

### SM3

`SM3( <str> )`

计算 SM3 256-bit

示例 `select sm3("abcd")`

### SM3SUM

`SM3SUM( <str> [ , <str> ... ] )`

计算 多个字符串 SM3 256-bit

示例 `select sm3sum("ab","cd")`

### SM4_DECRYPT

`SM4_DECRYPT( <str>, <key_str>[, <init_vector>][, <encryption_mode>])`

SM4 是一种国家标准的对称密钥加密算法，广泛应用于金融、通信、电子商务等领域。SM4_DECRYPT 函数用于对数据进行 SM4 解密。默认采用 `SM4_128_ECB` 算法。

### SM4_ENCRYPT

`SM4_ENCRYPT( <str>, <key_str>[, <init_vector>][, <encryption_mode>])`

SM4 是一种国家标准的对称密钥加密算法，广泛应用于金融、通信、电子商务等领域。SM4_ENCRYPT 函数用于对数据进行 SM4 加密。默认采用 `SM4_128_ECB` 算法。

### XXHASH_32

`XXHASH_32( <str> [ , <str> ... ] )`

计算输入字符串的 32 位 xxhash 值

示例 `select xxhash_32(NULL), xxhash_32("hello"), xxhash_32("hello", "world")`

### XXHASH_64

`XXHASH_64( <str> [ , <str> ... ] )`

计算输入字符串的 64 位 xxhash 值

示例 `select xxhash_64(NULL), xxhash_64("hello"), xxhash_64("hello", "world")`
