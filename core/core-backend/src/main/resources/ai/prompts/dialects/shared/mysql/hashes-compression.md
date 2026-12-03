`MD5(s)` 返回 32 位十六进制文本，`SHA1(s)` 和它的别名 `SHA(s)` 返回 40 位十六进制文本。
`SHA2(s,bits)` 支持 224、256、384、512 位，0 等同 256。MD5 和 SHA1 可用于历史格式核对。
`CRC32(s)` 返回整数校验值。比较摘要前统一空值、编码和拼接方式。
`RANDOM_BYTES(n)` 返回 n 个随机字节，n 为 1 至 1024，`LENGTH(RANDOM_BYTES(8))` 为 8。

`COMPRESS(s)` 返回压缩字节，`UNCOMPRESS(blob)` 还原字节，`UNCOMPRESSED_LENGTH(blob)` 返回原字节数。
例如 `UNCOMPRESSED_LENGTH(COMPRESS('abc'))` 为 3。展示字节时可先 HEX。

~~~sql
SELECT CHAR_LENGTH(SHA2('sample',256)), UNCOMPRESSED_LENGTH(COMPRESS('ABCD')),
       HEX(UNCOMPRESS(COMPRESS('ABCD')))
~~~

应得到 64、4、'41424344'。这些例子只使用公开常量。
