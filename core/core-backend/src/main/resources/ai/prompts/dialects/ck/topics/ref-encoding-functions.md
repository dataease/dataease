# encoding-functions · bech32Decode 至 unhex

> 在 ClickHouse 查 encoding-functions 的参数、写法或返回结果时读。

### bech32Decode

`bech32Decode(address[, 'raw'])`

适用于 25.6.0 起。返回一个元组 (hrp, data)，该元组是用于对该字符串进行编码的数据。数据为二进制格式。Tuple(String, String)

示例 `SELECT tup.1 AS hrp, hex(tup.2) AS data FROM (SELECT bech32Decode('bc1w508d6qejxtdg4y5r3zarvary0c5xw7kj7gz7z') AS tup)`

### bech32Encode

`bech32Encode(hrp, data[, witver | 'bech32' | 'bech32m'])`

适用于 25.6.0 起。返回一个 Bech32 地址字符串，由 human-readable 部分、始终为 &#39;1&#39; 的分隔符字符以及数据部分组成。字符串长度不会超过 90 个字符。如果算法无法从输入生成有效地址，则返回空字符串。String

示例 `SELECT bech32Encode('bc', unhex('751e76e8199196d454941c45d1b3a323f1433bd6'))`

### bin

`bin(arg)`

适用于 21.8.0 起。返回一个表示该参数二进制形式的字符串。String

示例 `SELECT bin(14)`

### bitPositionsToArray

`bitPositionsToArray(arg)`

适用于 21.7.0 起。返回一个数组，包含输入值二进制表示中为 1 的位的位置，按升序排列。Array(UInt64)

示例 `SELECT bitPositionsToArray(toInt8(1)) AS bit_positions`

### bitmaskToArray

`bitmaskToArray(num)`

返回一个数组，其中包含按升序排列的 2 的幂，这些幂的总和等于输入的数值。Array(UInt64)

示例 `SELECT bitmaskToArray(50) AS powers_of_two`

### bitmaskToList

`bitmaskToList(num)`

适用于 1.1.0 起。返回一个字符串，内容为以逗号分隔的 2 的各次幂。String

示例 `SELECT bitmaskToList(50) AS powers_list`

### char

`char(num1[, num2[, ...]])`

适用于 20.1.0 起。返回由给定字节构成的字符串。String

示例 `SELECT char(104.1, 101, 108.9, 108.9, 111) AS hello`

### hex

`hex(arg)`

适用于 1.1.0 起。返回一个表示参数十六进制形式的字符串。String

示例 `SELECT hex(1)`

### hilbertDecode

`hilbertDecode(tuple_size, code)`

适用于 24.6.0 起。返回指定大小的元组。Tuple(UInt64)

示例 `SELECT hilbertDecode(2, 31)`

### hilbertEncode

`-- Simplified mode hilbertEncode(args) -- Expanded mode hilbertEncode(range_mask, args)`

适用于 24.6.0 起。返回一个 UInt64 编码值。UInt64

示例 `SELECT hilbertEncode(3, 4)`

### mortonDecode

`-- Simple mode mortonDecode(tuple_size, code) -- Expanded mode mortonDecode(range_mask, code)`

适用于 24.6.0 起。返回一个指定大小的元组。Tuple(UInt64)

示例 `SELECT mortonDecode(3, 53)`

### mortonEncode

`-- Simplified mode mortonEncode(args) -- Expanded mode mortonEncode(range_mask, args)`

适用于 24.6.0 起。返回一个 UInt64 编码值。UInt64

示例 `SELECT mortonEncode(1, 2, 3)`

### sqidDecode

`sqidDecode(sqid)`

适用于 24.1.0 起。返回从 sqid 解码得到的数字数组。Array(UInt64)

示例 `SELECT sqidDecode('gXHfJ1C6dN')`

### sqidEncode

`sqidEncode(n1[, n2, ...])`

别名 sqid。返回一个哈希 ID，类型为 String

示例 `SELECT sqidEncode(1, 2, 3, 4, 5)`

### unbin

`unbin(arg)`

适用于 21.8.0 起。返回一个二进制字符串 (BLOB) 。String

示例 `SELECT UNBIN('001100000011000100110010'), UNBIN('0100110101111001010100110101000101001100')`

### unhex

`unhex(arg)`

适用于 1.1.0 起。返回一个二进制字符串 (BLOB) 。String

示例 `SELECT unhex('303132'), UNHEX('4D7953514C')`
