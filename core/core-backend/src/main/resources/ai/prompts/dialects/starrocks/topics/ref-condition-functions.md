# condition functions · case 至 nullif

> 按条件分支、空值补零、在候选值中取首个非空值或处理零分母时读。

{{shared:mysql/conditions}}

### coalesce

`coalesce(expr1,...)`

从左向右返回参数中的第一个非 NULL 表达式。

示例 `select coalesce(3,NULL,1,1)`
