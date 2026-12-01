# hash-functions · murmurHash3_32 至 wordShingleMinHashArgCaseInsensi

> 在 ClickHouse 查 hash-functions 的参数、写法或返回结果时读。

### murmurHash3_32

`murmurHash3_32(arg1[, arg2, ...])`

适用于 18.10.0 起。返回根据输入参数计算得到的哈希值。UInt32

示例 `SELECT murmurHash3_32(array('e','x','a'), 'mple', 10, toDateTime('2019-06-15 23:00:00')) AS MurmurHash3, toTypeName(MurmurHash3) AS type`

### murmurHash3_64

`murmurHash3_64(arg1[, arg2, ...])`

返回对输入参数计算得到的哈希值。UInt64

示例 `SELECT murmurHash3_64(array('e','x','a'), 'mple', 10, toDateTime('2019-06-15 23:00:00')) AS MurmurHash3, toTypeName(MurmurHash3) AS type`

### ngramMinHash

`ngramMinHash(string[, ngramsize, hashnum])`

适用于 21.1.0 起。返回一个包含两个哈希值的元组——最小值和最大值。Tuple

示例 `SELECT ngramMinHash('ClickHouse') AS Tuple`

### ngramMinHashArg

`ngramMinHashArg(string[, ngramsize, hashnum])`

适用于 21.1.0 起。返回一个包含两个元组的元组，每个内部元组包含 hashnum 个 n-gram。Tuple(String)

示例 `SELECT ngramMinHashArg('ClickHouse') AS Tuple`

### ngramMinHashArgCaseInsensitive

`ngramMinHashArgCaseInsensitive(string[, ngramsize, hashnum])`

适用于 21.1.0 起。返回一个元组，其中包含两个元组，每个元组包含 hashnum 个 n-gram。Tuple(Tuple(String))

示例 `SELECT ngramMinHashArgCaseInsensitive('ClickHouse') AS Tuple`

### ngramMinHashArgCaseInsensitiveUTF8

`ngramMinHashArgCaseInsensitiveUTF8(string[, ngramsize, hashnum])`

适用于 21.1.0 起。返回一个元组，其中包含两个元组，每个内部元组各包含 hashnum 个 n-gram。Tuple(Tuple(String))

示例 `SELECT ngramMinHashArgCaseInsensitiveUTF8('ClickHouse') AS Tuple`

### ngramMinHashArgUTF8

`ngramMinHashArgUTF8(string[, ngramsize, hashnum])`

适用于 21.1.0 起。返回一个元组，内含两个元组，每个元组包含 hashnum 个 n-gram。Tuple(Tuple(String))

示例 `SELECT ngramMinHashArgUTF8('ClickHouse') AS Tuple`

### ngramMinHashCaseInsensitive

`ngramMinHashCaseInsensitive(string[, ngramsize, hashnum])`

适用于 21.1.0 起。包含两个哈希值的 Tuple——最小值和最大值。Tuple(UInt64, UInt64). Tuple

示例 `SELECT ngramMinHashCaseInsensitive('ClickHouse') AS Tuple`

### ngramMinHashCaseInsensitiveUTF8

`ngramMinHashCaseInsensitiveUTF8(string [, ngramsize, hashnum])`

适用于 21.1.0 起。返回一个包含两个哈希值的元组——最小哈希值和最大发电哈希值。Tuple

示例 `SELECT ngramMinHashCaseInsensitiveUTF8('ClickHouse') AS Tuple`

### ngramMinHashUTF8

`ngramMinHashUTF8(string[, ngramsize, hashnum])`

适用于 21.1.0 起。返回一个包含两个哈希值 (最小值和最大值) 的元组。Tuple

示例 `SELECT ngramMinHashUTF8('ClickHouse') AS Tuple`

### ngramSimHash

`ngramSimHash(string[, ngramsize])`

适用于 21.1.0 起。返回为输入字符串计算得到的哈希值。UInt64

示例 `SELECT ngramSimHash('ClickHouse') AS Hash`

### ngramSimHashCaseInsensitive

`ngramSimHashCaseInsensitive(string[, ngramsize])`

适用于 21.1.0 起。哈希值。UInt64。UInt64

示例 `SELECT ngramSimHashCaseInsensitive('ClickHouse') AS Hash`

### ngramSimHashCaseInsensitiveUTF8

`ngramSimHashCaseInsensitiveUTF8(string[, ngramsize])`

适用于 21.1.0 起。返回计算得到的哈希值。UInt64

示例 `SELECT ngramSimHashCaseInsensitiveUTF8('ClickHouse') AS Hash`

### ngramSimHashUTF8

`ngramSimHashUTF8(string[, ngramsize])`

适用于 21.1.0 起。返回计算得到的哈希值。UInt64

示例 `SELECT ngramSimHashUTF8('ClickHouse') AS Hash`

### sipHash128

`sipHash128(arg1[, arg2, ...])`

适用于 1.1.0 起。返回一个 128 位的 SipHash 哈希值。FixedString(16)

示例 `SELECT hex(sipHash128('foo', '\x01', 3))`

### sipHash128Keyed

`sipHash128Keyed((k0, k1), [arg1, arg2, ...])`

适用于 23.2.0 起。类型为 FixedString(16) 的 128 位 SipHash 哈希值。FixedString(16)

示例 `SELECT hex(sipHash128Keyed((506097522914230528, 1084818905618843912),'foo', '\x01', 3))`

### sipHash128Reference

`sipHash128Reference(arg1[, arg2, ...])`

适用于 23.2.0 起。返回对输入参数计算得到的 128 位 SipHash 哈希值。FixedString(16)

### sipHash128ReferenceKeyed

`sipHash128ReferenceKeyed((k0, k1), arg1[, arg2, ...])`

适用于 23.2.0 起。返回对输入参数计算得到的 128 位 SipHash 哈希值。FixedString(16)

### sipHash64

`sipHash64(arg1[, arg2, ...])`

适用于 1.1.0 起。返回根据输入参数计算得到的哈希值。UInt64

示例 `SELECT sipHash64(array('e','x','a'), 'mple', 10, toDateTime('2019-06-15 23:00:00')) AS SipHash, toTypeName(SipHash) AS type`

### sipHash64Keyed

`sipHash64Keyed((k0, k1), arg1[,arg2, ...])`

适用于 23.2.0 起。返回对输入值计算得到的哈希值。UInt64

示例 `SELECT sipHash64Keyed((506097522914230528, 1084818905618843912), array('e','x','a'), 'mple', 10, toDateTime('2019-06-15 23:00:00')) AS SipHash, toTypeName(SipHash) AS type`

### wordShingleMinHash

`wordShingleMinHash(string[, shinglesize, hashnum])`

适用于 21.1.0 起。返回一个包含两个哈希的元组——最小值和最大值。Tuple(UInt64, UInt64)

### wordShingleMinHashArg

`wordShingleMinHashArg(string[, shinglesize, hashnum])`

适用于 1.1.0 起。返回一个元组，其中包含两个元组，每个元组包含 hashnum 个 word shingle。Tuple(Tuple(String))

### wordShingleMinHashArgCaseInsensitive

`wordShingleMinHashArgCaseInsensitive(string[, shinglesize, hashnum])`

适用于 21.1.0 起。返回一个元组，其中包含两个元组，每个元组包含 hashnum 个 word shingle。Tuple(Tuple(String))
