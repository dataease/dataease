# numeric functions · ROUND_BANKERS 至 XOR

> 在 Apache Doris 3.x 查询 numeric functions 的参数、写法或返回值时读。

### ROUND_BANKERS

`ROUND_BANKERS(<x> [ , <d>])`

将`x`使用银行家舍入法后，保留 d 位小数，`d`默认为 0。

示例 `select round_bankers(0.4)`

### SIGN

`SIGN(x)`

返回`x`的符号。负数，零或正数分别对应 -1，0 或 1。

示例 `select sign(3)`

### SIN

`SIN(<a>)`

计算参数的正弦值

示例 `select sin(1)`

### SQRT

`SQRT(<a>)`

返回一个值的平方根，要求输入值大于或等于 0。

示例 `select sqrt(9),sqrt(2)`

### TAN

`TAN(<x>)`

返回 x 的正切值，x 为弧度值

示例 `select tan(0),tan(1),tan(-1)`

### TANH

`TANH(<x>)`

返回 x 的双曲正切值。

示例 `select tanh(0),tanh(1)`

### TRUNCATE

`TRUNCATE(<x>, <d>)`

按照保留小数的位数 d 对 x 进行数值截取。

示例 `select truncate(124.3867, 2),truncate(124.3867, 0),truncate(124.3867, -2)`

### UUID_NUMERIC

`UUID_NUMERIC()`

返回一个 `LARGEINT` 类型的 `uuid`

示例 `select uuid_numeric()`

### WIDTH_BUCKET

`WIDTH_BUCKET(<expr>, <min_value>, <max_value>, <num_buckets>)`

在 min_value 和 max_value 划分的等宽区间中返回所在桶号。低于下界返回 0，达到或超过上界返回桶数加 1。

### XOR

`BOOLEAN xor BOOLEAN`

返回两个数字 XOR 的结果。
