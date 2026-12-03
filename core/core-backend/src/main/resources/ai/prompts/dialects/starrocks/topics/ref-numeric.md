# numeric · BIGINT 至 TINYINT

> 在 StarRocks 3.5 查询 numeric 的参数、写法或返回值时读。

### BIGINT

8 字节有符号整数，范围 [-9223372036854775808, 9223372036854775807]。

### BOOLEAN

`BOOLEAN`

BOOL 与 BOOLEAN 同义，用于表示 TRUE、FALSE 以及可空列上的 NULL。

示例 `SELECT TRUE`

### DECIMAL

`DECIMAL(precision, scale)`

十进制定点数。precision 为总位数，scale 为小数位数。

示例 `SELECT CAST(12.30 AS DECIMAL(10, 2))`

### DOUBLE

8 字节浮点数。

### FLOAT

4 字节浮点数。

### INT

4 字节有符号整数，范围 [-2147483648, 2147483647]。

### LARGEINT

16 字节有符号整数，范围 [-2^127 + 1, 2^127 - 1]。

### SMALLINT

2 字节有符号整数，范围 [-32768, 32767]。

### TINYINT

1 字节有符号整数，范围 [-128, 127]。
