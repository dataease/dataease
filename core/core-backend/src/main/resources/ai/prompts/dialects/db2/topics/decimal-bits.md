# 十进制浮点、整数位运算与校验值

> 需要比较 DECFLOAT、规范化小数、求逐位逻辑、散列或校验和时读。

### COMPARE_DECFLOAT

`COMPARE_DECFLOAT(x, y)`。用 SMALLINT 表示十进制浮点比较，包括无序情况。例如 `COMPARE_DECFLOAT(DECFLOAT(1),DECFLOAT(2))`。

### TOTALORDER

`TOTALORDER(x, y)`。在十进制浮点上按全序比较，排序区分特殊值与不同表示。例如 `TOTALORDER(DECFLOAT(1),DECFLOAT(2))`。

### NORMALIZE_DECFLOAT

`NORMALIZE_DECFLOAT(x)`。规范化 DECFLOAT，例如消除十进制浮点表示的多余末尾零。例如 `NORMALIZE_DECFLOAT(DECFLOAT('1.200'))`。

### QUANTIZE

`QUANTIZE(x, exponent_model)`。将 x 舍入到第二个十进制浮点数的指数。例如 `QUANTIZE(DECFLOAT('1.234'),DECFLOAT('0.01'))`。

### HASH

`HASH(s [, algorithm])`。散列输入，算法决定摘要位数；要显示二进制摘要可嵌套 HEX。例如 `HEX(HASH('abc',2))`。

### HASH4

`HASH4(s [, algorithm])`。返回用于查找的 32 位整数散列。例如 `HASH4('abc')`。

### HASH8

`HASH8(s [, algorithm])`。返回 64 位整数散列，结果依平台字节序。例如 `HASH8('abc')`。

### BITAND

`BITAND(x, y)`。整数逐位与。例如 `BITAND(5,3)`。

### INT2AND / INT4AND / INT8AND

`INT2AND(x, y)`。按 2、4、8 字节的整数执行逐位与；按类型宽度选函数。例如 `INT4AND(5,3)`。

### BITOR

`BITOR(x, y)`。整数逐位或。例如 `BITOR(5,3)`。

### INT2OR / INT4OR / INT8OR

`INT2OR(x, y)`。按 2、4、8 字节的整数执行逐位或；按类型宽度选函数。例如 `INT4OR(5,3)`。

### BITXOR

`BITXOR(x, y)`。整数逐位异或。例如 `BITXOR(5,3)`。

### INT2XOR / INT4XOR / INT8XOR

`INT2XOR(x, y)`。按 2、4、8 字节的整数执行逐位异或；按类型宽度选函数。例如 `INT4XOR(5,3)`。

### BITNOT

`BITNOT(x)`。整数逐位取反。例如 `BITNOT(5)`。

### INT2NOT / INT4NOT / INT8NOT

`INT2NOT(x)`。按 2、4、8 字节的整数执行逐位取反；按类型宽度选函数。例如 `INT4NOT(5)`。

### BITANDNOT

`BITANDNOT(x, y)`。整数逐位先对右值取反，再与左值相与。例如 `BITANDNOT(5,3)`。

对二进制位运算，BIT... 的输出类型由操作数类型决定；INT2...、INT4...、INT8... 可显式选择位宽。HASH4 返回 INTEGER，HASH8 返回 BIGINT。以文本呈现摘要时，HEX 返回散列字节的十六进制串，两个字符表示一个字节。
