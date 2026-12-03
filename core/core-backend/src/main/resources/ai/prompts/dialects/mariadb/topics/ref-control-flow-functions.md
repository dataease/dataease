# Control Flow Functions · CASE OPERATOR 至 NVL2

> 在 MariaDB 13.0.2 查 Control Flow Functions 的参数、写法或返回结果时读。

### CASE OPERATOR

`CASE value WHEN [compare_value] THEN result [WHEN [compare_value] THEN result ...] [ELSE result] END`

该示例返回 `one`。

示例 `SELECT CASE 1 WHEN 1 THEN 'one' WHEN 2 THEN 'two' ELSE 'more' END`

### IF Function

`IF(expr1,expr2,expr3)`

该示例返回 `3`。

示例 `SELECT IF(1>2,2,3)`

### IFNULL

`IFNULL(expr1,expr2) NVL(expr1,expr2)`

该示例返回 `1`。

示例 `SELECT IFNULL(1,0)`

### NULLIF

`NULLIF(expr1,expr2)`

该示例返回 `NULL`。

示例 `SELECT NULLIF(1,1)`

### NVL

NVL(expr, fallback) 是 IFNULL 的别名，原值非空时保留，例如 NVL(NULL, 7) 返回 7。

### NVL2

`NVL2(expr1,expr2,expr3)`

该示例返回 `2`。

示例 `SELECT NVL2(NULL,1,2)`
