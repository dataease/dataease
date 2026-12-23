# numeric · BIGINT 至 TINYINT

> 在 Apache Doris 3.x 查询 numeric 的参数、写法或返回值时读。

### BIGINT

BIGINT 8字节有符号整数，范围[-9223372036854775808, 9223372036854775807]

### BOOLEAN

BOOL, BOOLEAN 与TINYINT一样，0代表false，1代表true

### DECIMAL

`DECIMAL(precision, scale)`

precision 为总位数，scale 为小数位数，金额计算应根据业务精度选择。

示例 `SELECT CAST('12.30' AS DECIMAL(10,2))`

### DOUBLE

DOUBLE 8字节浮点数

### FLOAT

FLOAT 4字节浮点数

### INT

INT 4字节有符号整数，范围[-2147483648, 2147483647]

### LARGEINT

LARGEINT 16字节有符号整数，范围[-2^127 + 1 ~ 2^127 - 1]

### SMALLINT

SMALLINT 2字节有符号整数，范围[-32768, 32767]

### TINYINT

TINYINT 1字节有符号整数，范围[-128, 127]
