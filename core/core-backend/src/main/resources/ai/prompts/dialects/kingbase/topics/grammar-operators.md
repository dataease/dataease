# operators · SQL相关操作符 至 算术操作符

> 核对整数除法、数值比率、比较、模式匹配和算术操作符时读。

### SQL相关操作符

`operator operand`

`operand1 operator operand2`

`1+2*3`

### 文本匹配操作符

`string LIKE pattern [ESCAPE escape-character] string NOT LIKE pattern [ESCAPE escape-character]`

`'abc' LIKE 'abc' true 'abc' LIKE 'a%' true 'abc' LIKE '_b_' true 'abc' LIKE 'c' false`

### 比较操作符

`a BETWEEN x AND y`

`a >= x AND a <= y`

`a NOT BETWEEN x AND y`

### 算术操作符

整数除法计算比率时，先转为 numeric 保留小数，再用 NULLIF 处理零分母。例如 `CAST(3 AS numeric) / NULLIF(2, 0)` 得 1.5。
