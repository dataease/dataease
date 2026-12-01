# Comparison Operators · < 至 Not Equal Operator

> 在 MariaDB 13.0.2 查 Comparison Operators 的参数、写法或返回结果时读。

### <

`<`

示例 `SELECT (t1.a, t1.b) < (t2.x, t2.y) FROM t1 INNER JOIN t2`

### <=

`<=`

示例 `SELECT (t1.a, t1.b) <= (t2.x, t2.y) FROM t1 INNER JOIN t2`

### <=>

`<=>`

示例 `SELECT (t1.a, t1.b) <=> (t2.x, t2.y) FROM t1 INNER JOIN t2`

### =

`left_expr = right_expr`

示例 `SELECT (t1.a, t1.b) = (t2.x, t2.y) FROM t1 INNER JOIN t2`

### >

`>`

示例 `SELECT (t1.a, t1.b) > (t2.x, t2.y) FROM t1 INNER JOIN t2`

### >=

`>=`

示例 `SELECT (t1.a, t1.b) >= (t2.x, t2.y) FROM t1 INNER JOIN t2`

### BETWEEN AND

`expr BETWEEN min AND max`

该示例返回 `0`。

示例 `SELECT 1 BETWEEN 2 AND 3`

### COALESCE

`COALESCE(value,...)`

该示例返回 `1`。

示例 `SELECT COALESCE(NULL,1)`

### GREATEST

`GREATEST(value1,value2,...)`

该示例返回 `2`。

示例 `SELECT GREATEST(2,0)`

### IN

`expr IN (value,...)`

该示例返回 `0`。

示例 `SELECT 2 IN (0,3,5,7)`

### INTERVAL

`INTERVAL(N,N1,N2,N3,...)`

该示例返回 `3`。

示例 `SELECT INTERVAL(23, 1, 15, 17, 30, 44, 200)`

### IS

`IS boolean_value`

示例 `SELECT 1 IS TRUE, 0 IS FALSE, NULL IS UNKNOWN`

### IS NOT

`IS NOT boolean_value`

示例 `SELECT 1 IS NOT UNKNOWN, 0 IS NOT UNKNOWN, NULL IS NOT UNKNOWN`

### IS NOT NULL

`IS NOT NULL`

示例 `SELECT 1 IS NOT NULL, 0 IS NOT NULL, NULL IS NOT NULL`

### IS NULL

`IS NULL`

示例 `SELECT 1 IS NULL, 0 IS NULL, NULL IS NULL`

### ISNULL

`ISNULL(expr)`

该示例返回 `0`。

示例 `SELECT ISNULL(1+1)`

### LEAST

`LEAST(value1,value2,...)`

该示例返回 `0`。

示例 `SELECT LEAST(2,0)`

### NOT BETWEEN

`expr NOT BETWEEN min AND max`

该示例返回 `1`。

示例 `SELECT 1 NOT BETWEEN 2 AND 3`

### NOT IN

`expr NOT IN (value,...)`

该示例返回 `1`。

示例 `SELECT 2 NOT IN (0,3,5,7)`

### Not Equal Operator

`<>, !=`

示例 `SELECT (t1.a, t1.b) != (t2.x, t2.y) FROM t1 INNER JOIN t2`
