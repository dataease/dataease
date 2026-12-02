# condition functions · case 至 nullif

> 在 StarRocks 3.5 查询 condition functions 的参数、写法或返回值时读。

### case

`CASE expression WHEN expression1 THEN result1 [WHEN expression2 THEN result2] ... [WHEN expressionN THEN resultN] [ELSE result] END`

`CASE WHEN condition1 THEN result1 [WHEN condition2 THEN result2] ... [WHEN conditionN THEN resultN] [ELSE result] END`

`CASE WHEN expression = expression1 THEN result1 [WHEN expression = expression2 THEN result2] ... [WHEN expression = expressionN THEN resultN] [ELSE result] END`

CASE 是一种条件表达式，有两种写法：简单 CASE 表达式和搜索 CASE 表达式。

### coalesce

`coalesce(expr1,...)`

从左向右返回参数中的第一个非 NULL 表达式。

示例 `select coalesce(3,NULL,1,1)`

### if

`if(expr1,expr2,expr3)`

若参数 `expr1` 成立，返回结果 `expr2`，否则返回结果 `expr3`。

示例 `select if(true,1,2)`

### ifnull

`ifnull(expr1,expr2)`

若 `expr1` 不为 NULL，返回 `expr1`。若 `expr1` 为 NULL，返回 `expr2`。

示例 `select ifnull(2,4)`

### nullif

`nullif(expr1,expr2)`

若参数 `expr1` 与 `expr2` 相等，则返回 NULL，否则返回 `expr1` 的值。

示例 `select nullif(1,2)`
