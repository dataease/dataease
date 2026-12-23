# Hash · CHECKSUM 至 farmFingerprint64

> 在 Amazon Redshift 查 Hash 的参数、写法或返回结果时读。

### CHECKSUM

`CHECKSUM( expression )`

返回 INTEGER。

示例 `SELECT checksum(commission) from sales order by salesid limit 10`

### FNV_HASH

`FNV_HASH(value [, seed])`

返回 BIGINT。

示例 `SELECT fnv_hash(1)`

### MD5

`MD5( string )`

示例 `SELECT md5('Amazon Redshift')`

### MURMUR3_32_HASH

`MURMUR3_32_HASH(value [, seed])`

示例 `SELECT MURMUR3_32_HASH(1)`

### SHA1

`SHA1( string )`

示例 `SELECT sha1('Amazon Redshift')`

### SHA2

`SHA2( string, bits )`

示例 `SELECT sha2('Amazon Redshift', 256)`

### farmFingerprint64

`farmFingerprint64( expression )`

返回 BIGINT。

示例 `SELECT farmFingerprint64('Amazon Redshift')`
