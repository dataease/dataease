# operators · SQL相关操作符 至 算术操作符

> 在 KingbaseES V8 查 operators 的参数、写法或返回结果时读。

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

示例 `SELECT entrance_date FROM students WHERE SYSDATE - entrance_date > 365 ORDER BY entrance_date;`
