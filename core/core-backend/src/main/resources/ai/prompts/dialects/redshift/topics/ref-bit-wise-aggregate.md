# Bit-wise aggregate · BIT_AND 至 BOOL_OR

> 在 Amazon Redshift 查 Bit-wise aggregate 的参数、写法或返回结果时读。

### BIT_AND

`BIT_AND ( [DISTINCT | ALL] expression )`

示例 `SELECT city, bit_and(likes) from userlikes group by city order by city`

### BIT_OR

`BIT_OR ( [DISTINCT | ALL] expression )`

示例 `SELECT city, bit_or(likes) from userlikes group by city order by city`

### BOOL_AND

`BOOL_AND ( [DISTINCT | ALL] expression )`

示例 `SELECT state, bool_and(likesports) from users group by state order by state limit 5`

### BOOL_OR

`BOOL_OR ( [DISTINCT | ALL] expression )`

示例 `SELECT state, bool_or(likesports) from users group by state order by state limit 5`
