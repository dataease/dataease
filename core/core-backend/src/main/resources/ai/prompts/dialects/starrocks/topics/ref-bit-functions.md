# bit functions · bit_shift_left 至 bitxor

> 在 StarRocks 3.5 查询位运算、符号位、算术或逻辑右移时读。

### bit_shift_left

`bit_shift_left(value, shift)`

将一个数值或数值表达式的二进制表示向左移动指定的位数。该函数执行算术左移。

### bit_shift_right

`bit_shift_right(value, shift)`

算术右移，高位补符号位。`bit_shift_right(CAST(-2 AS INT), 1)` 得 −1。

### bit_shift_right_logical

`bit_shift_right_logical(value, shift)`

逻辑右移，高位补零。`bit_shift_right_logical(CAST(-2 AS INT), 1)` 得 2147483647。
两个函数均返回第一个参数的整数类型，任一参数为 NULL 时返回 NULL。这两种移位函数用于数据集 SQL。

### bitand

`BITAND(x,y)`

返回两个数值在按位进行 AND 运算后的结果。

示例 `select bitand(3,0)`

### bitnot

`BITNOT(x)`

返回参数 `x` 进行取反运算后的结果。

示例 `select bitnot(3)`

### bitor

`BITOR(x,y)`

返回两个数值在按位进行 OR 运算后的结果。

示例 `select bitor(3,0)`

### bitxor

`BITXOR(x,y)`

返回两个数值在按位 XOR 运算后的结果。

示例 `select bitxor(3,0)`
