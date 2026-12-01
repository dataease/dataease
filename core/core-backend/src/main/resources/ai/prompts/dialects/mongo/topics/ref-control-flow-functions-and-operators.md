# Control Flow Functions and Operators · CASE 至 NULLIF()

> 在 MongoDB Connector for BI 2.x 查 Control Flow Functions and Operators 的参数、写法或返回结果时读。

### CASE

`CASE value WHEN compare_value THEN result [WHEN compare_value THEN result ...] [ELSE result] END`

`CASE WHEN condition THEN result [WHEN condition THEN result ...] [ELSE result] END`

示例 `CASE WHEN amount > 0 THEN 1 ELSE 0 END`

### IF()

`IF(expr1,expr2,expr3)`

条件/转换的返回类型由表达式与目标类型决定。

示例 `IF(1=1,'yes','no')`

### IFNULL()

`IFNULL(expr1,expr2)`

条件/转换的返回类型由表达式与目标类型决定。

示例 `IFNULL(NULL,7)`

### NULLIF()

`NULLIF(expr1,expr2)`

条件/转换的返回类型由表达式与目标类型决定。

示例 `NULLIF(7,7)`
