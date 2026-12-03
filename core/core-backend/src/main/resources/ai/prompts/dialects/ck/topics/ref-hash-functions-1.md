# hash-functions · BLAKE3 至 murmurHash3_128

> 在 ClickHouse 查 hash-functions 的参数、写法或返回结果时读。

### BLAKE3

`BLAKE3(message)`

适用于 22.10.0 起。返回输入字符串的 32 字节 BLAKE3 哈希值，作为定长字符串返回。FixedString(32)

示例 `SELECT hex(BLAKE3('ABC'))`

### MD4

`MD4(s)`

返回给定输入字符串的 MD4 哈希值，类型为固定长度字符串。FixedString(16)

示例 `SELECT HEX(MD4('abc'))`

### MD5

`MD5(s)`

返回给定输入字符串的 MD5 哈希值，类型为定长字符串。FixedString(16)

示例 `SELECT HEX(MD5('abc'))`

### RIPEMD160

`RIPEMD160(s)`

返回给定输入字符串的 RIPEMD160 哈希值，作为定长字符串。FixedString(20)

示例 `SELECT HEX(RIPEMD160('The quick brown fox jumps over the lazy dog'))`

### SHA1

`SHA1(s)`

返回给定输入字符串的 SHA1 哈希值，作为长度为 20 的定长字符串类型返回。FixedString(20)

示例 `SELECT HEX(SHA1('abc'))`

### SHA224

`SHA224(s)`

返回给定输入字符串的 SHA224 哈希值，类型为定长字符串。FixedString(28)

示例 `SELECT HEX(SHA224('abc'))`

### SHA256

`SHA256(s)`

返回给定输入字符串的 SHA256 哈希值，类型为固定长度字符串。FixedString(32)

示例 `SELECT HEX(SHA256('abc'))`

### SHA384

`SHA384(s)`

适用于 1.1.0 起。返回给定输入字符串的 SHA384 哈希值，作为固定长度字符串。FixedString(48)

示例 `SELECT HEX(SHA384('abc'))`

### SHA512

`SHA512(s)`

返回给定输入字符串的 SHA512 哈希值，类型为定长字符串 FixedString(64)

示例 `SELECT HEX(SHA512('abc'))`

### SHA512_256

`SHA512_256(s)`

返回给定输入字符串的 SHA512&#95;256 哈希值，类型为固定长度字符串。FixedString(32)

示例 `SELECT HEX(SHA512_256('abc'))`

### URLHash

`URLHash(url[, N])`

适用于 1.1.0 起。返回 url 的计算哈希值。UInt64

### cityHash64

`cityHash64(arg1[, arg2, ...])`

适用于 1.1.0 起。返回输入参数计算得到的哈希值。UInt64

示例 `SELECT cityHash64(array('e','x','a'), 'mple', 10, toDateTime('2019-06-15 23:00:00')) AS CityHash, toTypeName(CityHash) AS type`

### farmFingerprint64

`farmFingerprint64(arg1[, arg2, ...])`

适用于 20.12.0 起。返回输入参数计算得到的哈希值。UInt64

示例 `SELECT farmFingerprint64(array('e','x','a'), 'mple', 10, toDateTime('2019-06-15 23:00:00')) AS FarmFingerprint, toTypeName(FarmFingerprint) AS type`

### farmHash64

`farmHash64(arg1[, arg2, ...])`

返回根据输入参数计算得到的哈希值。UInt64

示例 `SELECT farmHash64(array('e','x','a'), 'mple', 10, toDateTime('2019-06-15 23:00:00')) AS FarmHash, toTypeName(FarmHash) AS type`

### gccMurmurHash

`gccMurmurHash(arg1[, arg2, ...])`

适用于 20.1.0 起。返回根据输入参数计算得到的哈希值。UInt64

### halfMD5

`halfMD5(arg1[, arg2, ..., argN])`

适用于 1.1.0 起。返回给定输入参数计算得到的半长 MD5 哈希值，并以大端字节序的 UInt64 值返回。UInt64

示例 `SELECT HEX(halfMD5('abc', 'cde', 'fgh'))`

### hiveHash

`hiveHash(arg)`

返回输入字符串计算得到的 Hive 哈希值 (“hive hash”) 。Int32

示例 `SELECT hiveHash('Hello, world!')`

### icebergHash

`icebergHash(value)`

返回一个 32 位 Murmur3 哈希值 (x86 变体，种子为 0) ，类型为 Int32

示例 `SELECT icebergHash(1.0 :: Float32)`

### intHash32

`intHash32(arg)`

返回输入整数计算出的 32 位哈希值 UInt32

示例 `SELECT intHash32(42)`

### intHash64

`intHash64(int)`

适用于 1.1.0 起。64 位哈希值。UInt64

示例 `SELECT intHash64(42)`

### javaHash

`javaHash(arg)`

返回 arg 的哈希值 Int32

示例 `SELECT javaHash(toInt32(123))`

### javaHashUTF16LE

`javaHashUTF16LE(arg)`

适用于 20.1.0 起。返回 UTF-16LE 编码字符串计算得到的哈希值。Int32

示例 `SELECT javaHashUTF16LE(convertCharset('test', 'utf-8', 'utf-16le'))`

### jumpConsistentHash

`jumpConsistentHash(key, buckets)`

返回计算得到的哈希值。Int32

示例 `SELECT jumpConsistentHash(256, 4)`

### kafkaMurmurHash

`kafkaMurmurHash(arg1[, arg2, ...])`

适用于 23.4.0 起。返回对输入参数计算得到的哈希值。UInt32

### keccak256

`keccak256(message)`

适用于 25.4.0 起。返回输入字符串的 32 字节 Keccak-256 哈希值，作为定长字符串。FixedString(32)

示例 `SELECT hex(keccak256('hello'))`

### kostikConsistentHash

`kostikConsistentHash(input, n)`

适用于 22.6.0 起。别名 yandexConsistentHash。返回计算得到的哈希值。UInt16

示例 `SELECT kostikConsistentHash(16045690984833335023, 2)`

### metroHash64

`metroHash64(arg1[, arg2, ...])`

适用于 1.1.0 起。返回对输入参数计算得到的哈希值。UInt64

示例 `SELECT metroHash64(array('e','x','a'), 'mple', 10, toDateTime('2019-06-15 23:00:00')) AS MetroHash, toTypeName(MetroHash) AS type`

### murmurHash2_32

`murmurHash2_32(arg1[, arg2, ...])`

适用于 18.5.0 起。返回对输入参数计算得到的哈希值。UInt32

示例 `SELECT murmurHash2_32(array('e','x','a'), 'mple', 10, toDateTime('2019-06-15 23:00:00')) AS MurmurHash2, toTypeName(MurmurHash2) AS type`

### murmurHash2_64

`murmurHash2_64(arg1[, arg2, ...])`

返回根据输入参数计算得到的哈希值。UInt64

示例 `SELECT murmurHash2_64(array('e','x','a'), 'mple', 10, toDateTime('2019-06-15 23:00:00')) AS MurmurHash2, toTypeName(MurmurHash2) AS type`

### murmurHash3_128

`murmurHash3_128(arg1[, arg2, ...])`

返回对输入参数计算得到的 128 位 MurmurHash3 哈希值。FixedString(16)

示例 `SELECT hex(murmurHash3_128('foo', 'foo', 'foo'))`
