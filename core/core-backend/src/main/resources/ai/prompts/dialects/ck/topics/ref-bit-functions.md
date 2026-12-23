# bit-functions · bitAnd 至 bitXor

> 在 ClickHouse 查 bit-functions 的参数、写法或返回结果时读。

### bitAnd

`bitAnd(a, b)`

返回按位与运算 a AND b 的结果。

### bitCount

`bitCount(x)`

适用于 20.3.0 起。返回 x 中被置为 1 的位数。UInt8。

示例 `SELECT bin(333), bitCount(333)`

### bitHammingDistance

`bitHammingDistance(x, y)`

适用于 21.1.0 起。返回 x 和 y 之间的汉明距离 UInt8。

示例 `SELECT bitHammingDistance(111, 121)`

### bitNot

`bitNot(a)`

适用于 1.1.0 起。返回 ~a 的结果，即对 a 的各比特位取反后的值。

### bitOr

`bitOr(a, b)`

返回按位或运算 a OR b 的结果。

### bitRotateLeft

`bitRotateLeft(a, N)`

返回一个与 a 类型相同的旋转后值。(U)Int8/16/32/64

示例 `SELECT 99 AS a, bin(a), bitRotateLeft(a, 2) AS a_rotated, bin(a_rotated)`

### bitRotateRight

`bitRotateRight(a, N)`

适用于 1.1.0 起。返回旋转后的值，其类型与 a 相同。(U)Int8/16/32/64

示例 `SELECT 99 AS a, bin(a), bitRotateRight(a, 2) AS a_rotated, bin(a_rotated)`

### bitShiftLeft

`bitShiftLeft(a, N)`

返回移位后的值，其类型与 a 相同。

示例 `SELECT 99 AS a, bin(a), bitShiftLeft(a, 2) AS a_shifted, bin(a_shifted)`

### bitShiftRight

`bitShiftRight(a, N)`

适用于 1.1.0 起。返回位移后的值，类型与 a 相同。

示例 `SELECT 101 AS a, bin(a), bitShiftRight(a, 2) AS a_shifted, bin(a_shifted)`

### bitSlice

`bitSlice(s, offset[, length])`

适用于 22.2.0 起。返回一个包含所提取位的字符串，以二进制序列表示。结果始终填充到字节边界 (8 位的倍数) 。String

示例 `SELECT bin('Hello'), bin(bitSlice('Hello', 1, 8))`

### bitTest

`bitTest(a, i)`

返回 a 的二进制表示中位置为 i 的那一位的值，类型为 UInt8

示例 `SELECT bin(2), bitTest(2, 1)`

### bitTestAll

`bitTestAll(a, index1[, index2, ... , indexN])`

适用于 1.1.0 起。返回逻辑与运算的结果 UInt8

示例 `SELECT bitTestAll(43, 0, 1, 3, 5)`

### bitTestAny

`bitTestAny(a, index1[, index2, ... , indexN])`

适用于 1.1.0 起。返回逻辑或的结果。UInt8

示例 `SELECT bitTestAny(43, 0, 2)`

### bitXor

`bitXor(a, b)`

返回按位异或运算 a XOR b 的结果。
