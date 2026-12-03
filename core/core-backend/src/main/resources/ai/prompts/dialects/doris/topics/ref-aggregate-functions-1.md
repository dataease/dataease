# aggregate functions · ANY_VALUE 至 GROUPING_ID

> 在 Apache Doris 3.x 查询 aggregate functions 的参数、写法或返回值时读。

### ANY_VALUE

`ANY_VALUE(<expr>)`

返回分组中表达式或列的任意一个值。如果存在非 NULL 值，返回任意非 NULL 值，否则返回 NULL。

### APPROX_COUNT_DISTINCT

`APPROX_COUNT_DISTINCT(<expr>)`

Returns a value of type BIGINT.

### ARRAY_AGG

`ARRAY_AGG(<col>)`

将一列中的值（包括空值 null）串联成一个数组，可以用于多行转一行（行转列）。

### AVG

`AVG([DISTINCT] <expr>)`

计算指定列或表达式的所有非 NULL 值的平均值。

### AVG_WEIGHTED

`AVG_WEIGHTED(<x>, <weight>)`

计算加权算术平均值，即返回结果为：所有对应数值和权重的乘积相累加，除总的权重和。如果所有的权重和等于 0, 将返回 NaN。

### BITMAP_AGG

`BITMAP_AGG(<expr>)`

聚合某列的值（不包括任何空值）返回一行 bitmap 值，即多行转一行。

### BITMAP_INTERSECT

`BITMAP_INTERSECT(BITMAP <value>)`

聚合函数，用于计算分组后的 bitmap 交集。常见使用场景如：计算用户留存率。

### BITMAP_UNION

`BITMAP_UNION(<expr>)`

计算输入 Bitmap 的并集，返回新的 bitmap

### BITMAP_UNION_COUNT

`BITMAP_UNION_COUNT(<expr>)`

计算输入 Bitmap 的并集，返回其基数

### BITMAP_UNION_INT

`BITMAP_UNION_INT(<expr>)`

计算 TINYINT,SMALLINT 和 INT 类型的列中不同值的个数，返回值和 COUNT(DISTINCT expr) 相同

### COLLECT_LIST

`COLLECT_LIST(<expr> [,<max_size>])`

聚合函数，用于将某一列的所有值聚集成一个数组

### COLLECT_SET

`COLLECT_SET(<expr> [,<max_size>])`

聚合函数，聚合指定列的所有唯一值，去除重复的元素，并返回一个集合类型的结果。

### CORR

`CORR(<expr1>, <expr2>)`

计算两个随机变量的皮尔逊系数

### CORR_WELFORD

`CORR_WELFORD(<expr1>, <expr2>)`

采用 Welford 算法计算两个随机变量的皮尔逊系数，能够有效降低计算误差。

### COUNT

`COUNT(DISTINCT <expr> [,<expr>,...])`

`COUNT(*)`

`COUNT(<expr>)`

返回指定列的非 NULL 记录数，或者记录总数

### COUNT_BY_ENUM

`COUNT_BY_ENUM(<expr1>, <expr2>, ... , <exprN>)`

将列中数据看作枚举值，统计每个枚举值的个数。返回各个列枚举值的个数，以及非 null 值的个数与 null 值的个数。

### COVAR,COVAR_POP

`COVAR(<expr1>, <expr2>)`

计算两个数值型变量之间的协方差

### COVAR_SAMP

`COVAR_SAMP(<expr1>, <expr2>)`

计算两个数值型变量之间的样本协方差

### GROUP_ARRAY_INTERSECT

`GROUP_ARRAY_INTERSECT(<expr>)`

求出所有行中输入数组中的交集元素，返回一个新的数组

### GROUP_BIT_AND

`GROUP_BIT_AND(<expr>)`

对单个整数列或表达式中的所有值执行按位 and 运算

### GROUP_BIT_OR

`GROUP_BIT_OR(<expr>)`

对单个整数列或表达式中的所有值执行按位 or 运算

### GROUP_BIT_XOR

`GROUP_BIT_XOR(<expr>)`

对单个整数列或表达式中的所有值执行按位 xor 运算

### GROUP_BITMAP_XOR

`GROUP_BITMAP_XOR(<expr>)`

主要用于合并多个 bitmap 的值，并对结果进行按位 xor 计算

### GROUPING

`GROUPING( <column_expression> )`

用于在包含 CUBE、ROLLUP 或 GROUPING SETS 的 SQL 语句中，判断某个在 GROUP BY 子句中的列或表达式是否为汇总结果。当结果集中的数据行是由 CUBE、ROLLUP 或 GROUPING SETS 操作产生的汇总行时，该函数返回 1；否则返回 0。GROUPING 函数可在 SELECT、HAVING 和 ORDER BY 子句中使用。

### GROUPING_ID

`GROUPING_ID(<column_expression> [, ...])`

GROUPING_ID 是一个用于计算分组层级的函数。当 SQL 语句中使用了 GROUP BY 子句时，该函数可以在 SELECT、HAVING 或 ORDER BY 子句中使用，返回一个 BIGINT 值，该值表示各分组列聚合情况对应的二进制位图转换为十进制后的结果。
