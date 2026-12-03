# bit functions · bit_shift_left 至 bitxor

> 在 StarRocks 3.5 查询 bit functions 的参数、写法或返回值时读。

### bit_shift_left

`bit_shift_left(value, shift)`

将一个数值或数值表达式的二进制表示向左移动指定的位数。该函数执行算术左移。

### bit_shift_right

`bit_shift_right(value, shift)`

将一个数值或者数值表达式的二进制表示向右移动指定的位数。该函数执行逻辑右移。

### bit_shift_right_logical

`bit_shift_right_logical(value, shift)`

将一个数值或者数值表达式的二进制表示向右移动指定的位数。该函数执行算术右移。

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
