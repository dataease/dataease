# string type · BINARY / VARBINARY 至 VARCHAR

> 在 StarRocks 3.5 选择字符串类型，核对 CHAR、VARCHAR 或 VARBINARY 的字节上限时读。

### BINARY / VARBINARY

`BINARY(M)`

`VARBINARY(M)`

存放可变长度字节串，BINARY 是 VARBINARY 的别名。M 的单位是字节。

示例 `SELECT hex(x'abab')`

### CHAR

`CHAR(M)`

定长字符类型。M 限定字节长度，短值由系统填充。

### STRING

字符串，最大长度 65533 字节。

### VARCHAR

`VARCHAR(M)`

可变长字符类型，M 限定字节长度。
