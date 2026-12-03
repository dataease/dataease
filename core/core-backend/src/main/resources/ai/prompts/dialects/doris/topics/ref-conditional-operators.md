# conditional operators · Arithmetic Operators 至 Pattern Matching Operators

> 在 Apache Doris 3.x 查询 conditional operators 的参数、写法或返回值时读。

### Arithmetic Operators

`x + y`

`x - y`

`x * y`

`x / y`

`x % y`

对数值表达式执行加、减、乘、除或取余。括号可改变运算顺序。

示例 `SELECT 2 + 3 * 4`

### Comparison Operators

比较条件将一个表达式与另一个表达式进行比较。比较的结果可以是 TRUE、FALSE 或 UNKNOWN。

### Exists Operators

EXISTS 条件用于测试子查询中行的存在性。

### Full Text Search Operators

全文检索操作符判断一个列是否满足指定的全文检索条件（关键词、短语等），结果可以是 TRUE、FALSE 或 UNKNOWN。

### In Operators

IN 操作符测试一个值是否属于某个值列表或子查询中的成员。

### Pattern Matching Operators

模式匹配操作符用于比较字符类型的数据。
