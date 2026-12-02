# bitwise functions · BIT_COUNT 至 XOR | Bitwise Functions

> 在 Apache Doris 3.x 查询 bitwise functions 的参数、写法或返回值时读。

### BIT_COUNT

`BIT_COUNT( <x>)`

用于返回一个整数值的二进制表示中 1 的位数。这个函数可以用于快速统计某个整数在二进制表示中“活跃”的位数，通常用于分析数据的分布或进行某些位运算

示例 `select BIT_COUNT(8), BIT_COUNT(-1)`

### BIT_LENGTH

`BIT_LENGTH( <str>)`

用于返回一个字符串的 二进制表示 中 位数（即总的二进制位数）。它计算的是字符串的二进制编码所占的位数。

示例 `select BIT_LENGTH("abc"), BIT_LENGTH("中国"), BIT_LENGTH(123)`

### BIT_SHIFT_LEFT

`BIT_SHIFT_LEFT( <x>, <bits>)`

用于 左移 操作的函数，通常用于执行 位移操作，将二进制数字的所有位向左移动指定的位数。它是位运算的一种形式，常用于处理二进制数据或进行高效的数学计算。

示例 `select BIT_SHIFT_LEFT(5, 2), BIT_SHIFT_LEFT(-5, 2), BIT_SHIFT_LEFT(9223372036854775807, 1)`

### BIT_SHIFT_RIGHT

`BIT_SHIFT_RIGHT( <x>, <bits>)`

用于 右移 位运算，通常用于将二进制数字的所有位向右移动指定的位数。这种操作通常用于处理二进制数据，或者用于一些数学计算（如除法的高效实现）。

示例 `select BIT_SHIFT_RIGHT(1024,3), BIT_SHIFT_RIGHT(-1,1), BIT_SHIFT_RIGHT(100, -1)`

### BITAND

`BITAND( <lhs>, <rhs>)`

用于执行 按位与（bitwise AND）运算。按位与运算会对两个整数的每一位进行比较，当两个对应的二进制位都为 1 时，结果才为 1，否则为 0。

示例 `select BITAND(3,5), BITAND(4,7)`

### BITNOT

`BITNOT( <x>)`

用于对整数进行按位取反操作。

示例 `select BITNOT(7), BITNOT(-127)`

### BITOR

`BITOR( <lhs>, <rhs>)`

用于对两个整数进行按位或操作。

示例 `select BITOR(3,5), BITOR(4,7)`

### XOR | Bitwise Functions

`<lhs> XOR <rhs>`

用于对两个 BOOLEAN 值进行按位异或操作。
