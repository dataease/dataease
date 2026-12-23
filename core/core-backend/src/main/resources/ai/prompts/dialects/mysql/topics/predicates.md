# 布尔判断、比较、空值和分支

> 比较字段、空值补零、处理 NULL、选择条件分支，或辨别运算优先级与位运算时读。

{{shared:mysql/conditions}}

{{shared:mysql/comparisons}}

数值位运算按 64 位无符号整数计算。8.0 的二进制串按条件可逐字节操作，二元串运算要等长。

括号最明确。常用优先级从高到低依次为 INTERVAL、BINARY/COLLATE、!、一元负号/位取反、^、乘除余、加减、位移、&、|、比较（含 IS、
LIKE、REGEXP、IN）、BETWEEN/CASE、NOT、AND、XOR、OR。模式会移动 NOT/|| 的位置。SET 等赋值位置的 `=` 表示赋值。
