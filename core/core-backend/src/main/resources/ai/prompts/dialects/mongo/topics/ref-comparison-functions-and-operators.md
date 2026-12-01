# Comparison Functions and Operators · != / <> 至 NOT IN()

> 在 MongoDB Connector for BI 2.x 查 Comparison Functions and Operators 的参数、写法或返回结果时读。

### != / <>

`<>`

`!=`

示例 `amount != 2`

### <

`<`

示例 `amount < 2`

### <=

`<=`

示例 `amount <= 2`

### <=>

`<=>`

示例 `amount <=> 2`

### =

`=`

示例 `amount = 2`

### >

`>`

示例 `amount > 2`

### >=

`>=`

示例 `amount >= 2`

### BETWEEN ... AND ...

`expr BETWEEN min AND max`

示例 `amount BETWEEN 10 AND 20`

### COALESCE()

`COALESCE(value,...)`

条件/转换的返回类型由表达式与目标类型决定。

示例 `COALESCE(NULL,7)`

### EXISTS()

`EXISTS(query)`

示例 `EXISTS (SELECT 1 FROM orders WHERE amount=10)`

### GREATEST()

`GREATEST(value1,value2,...)`

条件/转换的返回类型由表达式与目标类型决定。

示例 `GREATEST(2,3)`

### IN()

`expr IN (value,...)`

示例 `amount IN (10,20)`

### INTERVAL(N,N1,N2,...)

`INTERVAL(N,N1,N2,N3,...)`

条件/转换的返回类型由表达式与目标类型决定。

示例 `INTERVAL(4,2,5,8)`

### IS

`IS boolean_value`

示例 `(amount>0) IS TRUE`

### IS NOT

`IS NOT boolean_value`

示例 `(amount>0) IS NOT TRUE`

### IS NOT NULL

`IS NOT NULL`

示例 `amount IS NOT NULL`

### IS NULL

`IS NULL`

示例 `amount IS NULL`

### ISNULL()

`ISNULL(expr)`

条件/转换的返回类型由表达式与目标类型决定。

示例 `ISNULL(NULL)`

### LEAST()

`LEAST(value1,value2,...)`

条件/转换的返回类型由表达式与目标类型决定。

示例 `LEAST(2,3)`

### LIKE

`expr LIKE pat [ESCAPE 'escape_char']`

示例 `city LIKE '杭%'`

### NOT BETWEEN ... AND ...

`expr NOT BETWEEN min AND max`

示例 `amount NOT BETWEEN 10 AND 20`

### NOT IN()

`expr NOT IN (value,...)`

示例 `amount NOT IN (10,20)`
