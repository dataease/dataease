# hash functions · murmur_hash3_32 至 xx_hash3_64

> 在 StarRocks 3.5 计算字符串哈希值，选择 Murmur3 或 xxHash3 的整数位宽时读。

### murmur_hash3_32

`INT MURMUR_HASH3_32(VARCHAR input, ...)`

返回输入字符串的 32 位 murmur3 hash 值。

### xx_hash3_128

`LARGEINT XX_HASH3_128(VARCHAR input, ...)`

返回输入字符串的 128 位 xxhash3 hash 值。

### xx_hash3_64

`BIGINT XX_HASH3_64(VARCHAR input, ...)`

返回输入字符串的 64 位 xxhash3 hash 值。xx_hash3_64 使用 AVX2 指令集，提供比 murmur_hash3_32 更快的速度和更优的性能。
