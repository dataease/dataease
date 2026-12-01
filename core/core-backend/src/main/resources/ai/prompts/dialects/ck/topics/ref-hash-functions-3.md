# hash-functions · wordShingleMinHashArgCaseInsensi 至 xxh3_128

> 在 ClickHouse 查 hash-functions 的参数、写法或返回结果时读。

### wordShingleMinHashArgCaseInsensitiveUTF8

`wordShingleMinHashArgCaseInsensitiveUTF8(string[, shinglesize, hashnum])`

适用于 21.1.0 起。返回一个元组，其中包含两个元组，每个元组包含 hashnum 个 word shingle。Tuple(Tuple(String))

### wordShingleMinHashArgUTF8

`wordShingleMinHashArgUTF8(string[, shinglesize, hashnum])`

适用于 21.1.0 起。返回一个包含两个元组的元组，每个元组包含 hashnum 个 word shingle。Tuple(Tuple(String))

### wordShingleMinHashCaseInsensitive

`wordShingleMinHashCaseInsensitive(string[, shinglesize, hashnum])`

适用于 21.1.0 起。返回一个包含两个哈希值的元组——最小哈希和最大哈希。Tuple(UInt64, UInt64)

### wordShingleMinHashCaseInsensitiveUTF8

`wordShingleMinHashCaseInsensitiveUTF8(string[, shinglesize, hashnum])`

适用于 21.1.0 起。返回一个包含两个哈希值的元组 —— 最小哈希值和最大哈希值。Tuple(UInt64, UInt64)

### wordShingleMinHashUTF8

`wordShingleMinHashUTF8(string[, shinglesize, hashnum])`

适用于 21.1.0 起。返回一个包含两个哈希值 (最小值和最大值) 的元组。Tuple(UInt64, UInt64)

### wordShingleSimHash

`wordShingleSimHash(string[, shinglesize])`

适用于 21.1.0 起。返回计算得到的哈希值。UInt64

### wordShingleSimHashCaseInsensitive

`wordShingleSimHashCaseInsensitive(string[, shinglesize])`

适用于 21.1.0 起。返回计算得到的哈希值。UInt64

### wordShingleSimHashCaseInsensitiveUTF8

`wordShingleSimHashCaseInsensitiveUTF8(string[, shinglesize])`

适用于 1.1.0 起。返回计算得到的哈希值。UInt64

### wordShingleSimHashUTF8

适用于 21.1.0 起。返回计算得到的哈希值。UInt64

### wyHash64

`wyHash64(arg)`

返回计算得到的 64 位哈希值，类型为 UInt64

示例 `SELECT wyHash64('ClickHouse') AS Hash`

### xxHash32

`xxHash32(arg)`

适用于 20.1.0 起。返回输入字符串计算得到的 32 位哈希值。UInt32

示例 `SELECT xxHash32('Hello, world!')`

### xxHash64

`xxHash64(arg)`

返回输入字符串计算得到的 64 位哈希值。UInt64

示例 `SELECT xxHash64('Hello, world!')`

### xxh3

`xxh3(expr)`

返回计算得到的 64 位 xxh3 哈希值，类型为 UInt64

示例 `SELECT xxh3('ClickHouse')`

### xxh3_128

`xxh3_128(expr)`

返回计算得到的 128 位 xxh3 哈希值 UInt128

示例 `SELECT hex(xxh3_128('ClickHouse'))`
